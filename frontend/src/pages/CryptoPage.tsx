/**
 * 密码运算工作台：在同一页面提供 SM4-GCM 加解密与 SM2-SM3 签名/验签四种模式。
 *
 * 数据来源：
 * - 密钥下拉：queryKey ['keys', 'all'] → api.keys({ size: 200 })；
 * - 算法开关：queryKey ['algorithms'] → api.algorithms()；
 * - 运算请求不缓存，经 api.encrypt/decrypt/sign/verify 直接提交。
 *
 * 编码约定：界面输入输出为 UTF-8 文本；接口中 plaintext/aad/message 及解密返回的
 * plaintext 使用 Base64，信封（envelope）与签名（signature）本身即 Base64 文本，直接透传。
 *
 * 权限：USER 只看到并使用自己的可用密钥；ADMIN 可代操作他人密钥（页面提示 L3 审计）。
 * 解密无需选择密钥，由信封头解析 keyId 与版本。
 */
import type { Icon } from '@phosphor-icons/react';
import {
  CheckCircle,
  LockSimple,
  LockSimpleOpen,
  PencilSimple,
  ShieldCheck,
  Warning,
  WarningCircle,
} from '@phosphor-icons/react';
import { useQuery } from '@tanstack/react-query';
import { useEffect, useMemo, useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { CryptoMeta, KeyView, SignMeta } from '../api/types';
import { useAuth } from '../auth';
import { CodeBlock } from '../components/CodeBlock';
import { Field } from '../components/Field';
import { PageHeader } from '../components/PageHeader';
import { useToast } from '../components/Toast';
import { base64ToText, textToBase64 } from '../lib/base64';
import { formatBytes, shortHash } from '../lib/format';

// 四种运算模式；切换模式会清空右侧输出和错误提示。
type TabKey = 'encrypt' | 'decrypt' | 'sign' | 'verify';

// 最近一次运算的结果：text 供 CodeBlock 展示/复制，meta 驱动 MetaPanel，valid 仅验签使用。
interface OutputState {
  text: string;
  meta?: CryptoMeta | SignMeta;
  valid?: boolean;
}

// 标签页配置：顺序与图标对应四种运算模式。
const TABS: { key: TabKey; label: string; icon: Icon }[] = [
  { key: 'encrypt', label: '加密', icon: LockSimple },
  { key: 'decrypt', label: '解密', icon: LockSimpleOpen },
  { key: 'sign', label: '签名', icon: PencilSimple },
  { key: 'verify', label: '验签', icon: CheckCircle },
];

// 各模式的输入框标签、占位符与执行按钮文案。
const TAB_CONFIG: Record<TabKey, { inputLabel: string; placeholder: string; action: string }> = {
  encrypt: { inputLabel: '明文', placeholder: '输入待加密文本，空串也可加密', action: '执行加密' },
  decrypt: { inputLabel: '信封 Base64', placeholder: '粘贴信封 Base64', action: '执行解密' },
  sign: { inputLabel: '消息', placeholder: '输入待签名消息', action: '执行签名' },
  verify: { inputLabel: '消息', placeholder: '输入原始消息', action: '执行验签' },
};

/**
 * 密码运算主组件：管理当前模式、密钥选择、表单输入、运行态与结果展示。
 * 密钥列表按当前模式所需用途过滤，并排除冻结、非 ACTIVE 或算法已停用的密钥。
 */
export function CryptoPage() {
  const { user } = useAuth();
  const toast = useToast();
  // 当前模式与表单状态：keyId 用于加密/签名/验签，aad 用于加解密，signature 仅用于验签。
  const [tab, setTab] = useState<TabKey>('encrypt');
  const [keyId, setKeyId] = useState<string>();
  const [input, setInput] = useState('');
  const [aad, setAad] = useState('');
  const [signature, setSignature] = useState('');
  // 当前模式的展示结果、请求错误与执行中状态；切换模式时前两者会被清空。
  const [output, setOutput] = useState<OutputState>({ text: '' });
  const [error, setError] = useState<string | null>(null);
  const [running, setRunning] = useState(false);

  // 密钥列表最多拉取 200 条后在本地过滤；算法列表用于识别被管理员停用的算法。
  const keysQuery = useQuery({ queryKey: ['keys', 'all'], queryFn: () => api.keys({ size: 200 }) });
  const algorithmsQuery = useQuery({ queryKey: ['algorithms'], queryFn: () => api.algorithms() });

  // 已停用算法集合：驱动顶部告警提示，并从密钥下拉选项中排除对应密钥。
  const disabledAlgorithms = useMemo(
    () => new Set((algorithmsQuery.data ?? []).filter((item) => !item.enabled).map((item) => item.algorithm)),
    [algorithmsQuery.data],
  );

  // 仅保留 ACTIVE、未冻结、算法启用且用途匹配当前模式的密钥；ADMIN 的代操作密钥也在其中。
  const options = useMemo(() => {
    const requiredPurpose =
      tab === 'encrypt' ? 'ENCRYPT' : tab === 'decrypt' ? 'DECRYPT' : tab === 'sign' ? 'SIGN' : 'VERIFY';
    return (keysQuery.data?.items ?? []).filter(
      (key) =>
        key.state === 'ACTIVE' &&
        !key.frozen &&
        !disabledAlgorithms.has(key.algorithm) &&
        key.purposes.includes(requiredPurpose),
    );
  }, [keysQuery.data, tab, disabledAlgorithms]);

  // 当前密钥被过滤掉时（切换模式或数据刷新），自动回退到第一个可用密钥。
  useEffect(() => {
    if (!options.some((key) => key.id === keyId)) {
      setKeyId(options[0]?.id);
    }
  }, [keyId, options]);

  const selectedKey = options.find((key) => key.id === keyId);
  const config = TAB_CONFIG[tab];
  // 解密模式不选择密钥，由后端从信封头读取 keyId 与密钥版本。
  const needsKey = tab !== 'decrypt';

  /**
   * 执行当前模式的运算。
   * Base64 转换（lib/base64）：明文、消息与可选 AAD 在提交前经 textToBase64 编码；
   * 信封和签名输入框直接接收 Base64 文本（会 trim 首尾空白）并原样提交；解密返回的
   * plaintext 经 base64ToText 解码为文本展示；验签结果以 JSON 展示 valid 与 meta。
   * 错误处理：未选密钥在本地抛错，其余错误通过 errorText 映射后端错误码并显示在左侧；
   * 验签失败是 200 + valid=false，不作为 HTTP 错误处理。
   */
  async function execute() {
    setRunning(true);
    setError(null);
    try {
      if (tab === 'encrypt') {
        if (!keyId) throw new Error('请选择密钥');
        // 加密：明文与可选 AAD 转 Base64；返回的信封 Base64 仅用于右侧展示和复制。
        const result = await api.encrypt({
          keyId,
          plaintext: textToBase64(input),
          aad: aad ? textToBase64(aad) : undefined,
        });
        setOutput({ text: result.envelope, meta: result.meta });
        toast.success('加密完成');
      } else if (tab === 'decrypt') {
        // 解密：信封已是 Base64（trim 掉首尾空白），AAD 文本转 Base64；明文返回值解码回文本。
        const result = await api.decrypt({
          envelope: input.trim(),
          aad: aad ? textToBase64(aad) : undefined,
        });
        setOutput({ text: base64ToText(result.plaintext), meta: result.meta });
        toast.success('解密完成');
      } else if (tab === 'sign') {
        if (!keyId) throw new Error('请选择密钥');
        // 签名：消息文本转 Base64，返回的 SM2 DER 签名本身是 Base64，直接展示。
        const result = await api.sign({ keyId, message: textToBase64(input) });
        setOutput({ text: result.signature, meta: result.meta });
        toast.success('签名完成');
      } else {
        if (!keyId) throw new Error('请选择密钥');
        // 验签：消息文本转 Base64，签名 Base64 去首尾空白后提交；valid=false 也返回 200。
        const result = await api.verify({
          keyId,
          message: textToBase64(input),
          signature: signature.trim(),
        });
        setOutput({
          text: JSON.stringify({ valid: result.valid, meta: result.meta }, null, 2),
          meta: result.meta,
          valid: result.valid,
        });
        if (result.valid) toast.success('验签通过');
        else toast.warning('验签失败：签名或消息不匹配');
      }
    } catch (requestError) {
      // 本地未选密钥直接提示；后端错误统一转为可读文案，保留在表单下方供查看。
      if (requestError instanceof Error && requestError.message === '请选择密钥') {
        setError('请选择密钥');
      } else {
        setError(errorText(requestError));
      }
    } finally {
      setRunning(false);
    }
  }

  // 切换模式时清空上一次输出与错误，避免不同模式的文本/元数据混淆。
  function switchTab(next: TabKey) {
    setTab(next);
    setOutput({ text: '' });
    setError(null);
  }

  return (
    <>
      <PageHeader eyebrow="CRYPTO WORKBENCH" title="密码运算" description="SM4-GCM · SM2-SM3" />

      {/* 密钥列表加载失败时展示后端错误文案；算法停用状态另行告警。 */}
      {keysQuery.isError ? (
        <div role="alert" className="alert alert-error mb-4 text-sm">
          <Warning size={18} weight="fill" />
          <span>{errorText(keysQuery.error)}</span>
        </div>
      ) : null}
      {/* 已停用算法告警：对应算法密钥已在 options 中过滤，不会出现在下拉列表。 */}
      {disabledAlgorithms.size > 0 ? (
        <div role="alert" className="alert alert-warning mb-4 text-sm">
          <Warning size={18} weight="fill" />
          <span>已停用：{Array.from(disabledAlgorithms).join('、')}</span>
        </div>
      ) : null}
      {/* ADMIN 代操作他人密钥会由后端记录 adminOverride 并提升到 L3 审计。 */}
      {user?.role === 'ADMIN' ? (
        <div role="note" className="alert alert-info mb-4 text-sm">
          <WarningCircle size={18} weight="fill" />
          <span>管理员代操作记 L3 审计</span>
        </div>
      ) : null}

      <section className="kf-card p-4 sm:p-5">
        <div role="tablist" className="tabs tabs-boxed mb-5 w-fit bg-base-200 p-1">
          {TABS.map((item) => {
            const TabIcon = item.icon;
            const active = tab === item.key;
            return (
              <button
                key={item.key}
                type="button"
                role="tab"
                aria-selected={active}
                className={`tab gap-1.5 ${active ? 'tab-active bg-base-100 font-semibold shadow-sm' : ''}`}
                onClick={() => switchTab(item.key)}
              >
                <TabIcon size={15} weight={active ? 'fill' : 'regular'} />
                {item.label}
              </button>
            );
          })}
        </div>

        <div className="grid gap-5 lg:grid-cols-2">
          <div className="min-w-0">
            {/* 加密/签名/验签必须选择用途匹配的可用密钥；解密由信封头解析密钥。 */}
            {needsKey ? (
              <div className="mb-4">
                <Field
                  label="密钥"
                  htmlFor="crypto-key"
                  hint={
                    selectedKey
                      ? `用途 ${selectedKey.purposes.join(', ')}${user?.role === 'ADMIN' && user.id !== selectedKey.ownerId ? ` · 代操作 ${shortHash(selectedKey.ownerId, 10)}` : ''}`
                      : '没有可用密钥'
                  }
                >
                  <select
                    id="crypto-key"
                    className="select select-bordered w-full"
                    value={keyId ?? ''}
                    onChange={(event) => setKeyId(event.target.value || undefined)}
                  >
                    {options.length === 0 ? <option value="">没有可用密钥</option> : null}
                    {options.map((key: KeyView) => (
                      <option key={key.id} value={key.id}>
                        {key.name} · v{key.activeVersion} · {key.algorithm}
                      </option>
                    ))}
                  </select>
                </Field>
              </div>
            ) : (
              <div role="note" className="alert alert-info mb-4 py-2.5 text-xs">
                <WarningCircle size={16} weight="fill" />
                <span>解密从信封头读取 keyId 与版本</span>
              </div>
            )}

            {/* AAD 仅加解密模式使用：文本会转为 Base64 提交，并参与 GCM 认证。 */}
            {tab === 'encrypt' || tab === 'decrypt' ? (
              <div className="mb-4">
                <Field label="AAD（可选）" htmlFor="crypto-aad">
                  <input
                    id="crypto-aad"
                    className="input input-bordered w-full"
                    placeholder="archive-2026"
                    value={aad}
                    onChange={(event) => setAad(event.target.value)}
                  />
                </Field>
              </div>
            ) : null}

            <div className="mb-4">
              <Field label={config.inputLabel} htmlFor="crypto-input">
                <textarea
                  id="crypto-input"
                  className="textarea textarea-bordered w-full"
                  rows={7}
                  placeholder={config.placeholder}
                  value={input}
                  onChange={(event) => setInput(event.target.value)}
                />
              </Field>
            </div>

            {/* 验签模式额外提供签名输入框，填写 Base64 编码的 SM2 DER 签名。 */}
            {tab === 'verify' ? (
              <div className="mb-4">
                <Field label="签名 Base64" htmlFor="crypto-signature">
                  <textarea
                    id="crypto-signature"
                    className="textarea textarea-bordered w-full"
                    rows={3}
                    placeholder="粘贴 SM2 DER 签名 Base64"
                    value={signature}
                    onChange={(event) => setSignature(event.target.value)}
                  />
                </Field>
              </div>
            ) : null}

            {error ? (
              <div role="alert" className="alert alert-error mb-4 py-2.5 text-xs">
                <WarningCircle size={16} weight="fill" />
                <span>{error}</span>
              </div>
            ) : null}

            <button
              type="button"
              className="btn btn-primary w-full gap-1.5"
              disabled={running}
              onClick={execute}
            >
              {running ? <span className="loading loading-spinner loading-sm" /> : <ShieldCheck size={17} />}
              {config.action}
            </button>

            <p className="mt-3 text-[11px] leading-relaxed text-base-content/45">
              信封 59 B 开销 · 载荷 ≤ 1 MiB · AAD ≤ 4 KiB · 验签失败返回 200 + valid=false
            </p>
          </div>

          <div className="min-w-0">
            {/* 输出区：加密展示信封 Base64，签名展示签名 Base64，解密展示明文，验签展示 JSON。 */}
            <CodeBlock
              value={output.text}
              label={tab === 'encrypt' ? '信封 Base64' : tab === 'sign' ? '签名 Base64' : '输出'}
              minHeight={220}
            />
            {/* 验签结果：接口返回 valid，这里用成功/警告条明确提示签名是否有效。 */}
            {output.valid !== undefined ? (
              <div
                role="status"
                className={`alert mt-3 py-2.5 text-sm ${output.valid ? 'alert-success' : 'alert-warning'}`}
              >
                {output.valid ? <CheckCircle size={17} weight="fill" /> : <Warning size={17} weight="fill" />}
                <span>{output.valid ? '签名有效' : '签名无效'}</span>
              </div>
            ) : null}
            {output.meta ? <MetaPanel meta={output.meta} /> : null}
          </div>
        </div>
      </section>
    </>
  );
}

/**
 * 展示运算返回的元数据。
 * 以是否包含 messageDigest 区分 SignMeta（签名/验签）和 CryptoMeta（加解密）：
 * 前者展示消息摘要与用户 ID，后者展示明文字节、信封字节与 requestId。
 */
function MetaPanel({ meta }: { meta: CryptoMeta | SignMeta }) {
  const isSign = 'messageDigest' in meta;
  return (
    <dl className="mt-4 grid gap-x-5 gap-y-3 rounded-xl border border-base-300 bg-base-200/40 p-4 text-xs sm:grid-cols-2">
      <div>
        <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">keyId</dt>
        <dd className="mt-0.5 font-mono">{shortHash(meta.keyId, 24)}</dd>
      </div>
      <div>
        <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">版本</dt>
        <dd className="mt-0.5 font-mono">v{meta.keyVersion}</dd>
      </div>
      <div>
        <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">算法</dt>
        <dd className="mt-0.5">{meta.alg}</dd>
      </div>
      {isSign ? (
        <>
          <div className="sm:col-span-2">
            <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
              消息摘要
            </dt>
            <dd className="mt-0.5 break-all font-mono text-[11px]">{meta.messageDigest}</dd>
          </div>
          <div className="sm:col-span-2">
            <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
              用户 ID
            </dt>
            <dd className="mt-0.5 break-all font-mono text-[11px]">{meta.userId}</dd>
          </div>
        </>
      ) : (
        <>
          <div>
            <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
              明文字节
            </dt>
            <dd className="mt-0.5">{formatBytes(meta.plaintextBytes)}</dd>
          </div>
          <div>
            <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
              信封字节
            </dt>
            <dd className="mt-0.5">{formatBytes(meta.envelopeBytes)}</dd>
          </div>
          <div className="sm:col-span-2">
            <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
              requestId
            </dt>
            <dd className="mt-0.5 break-all font-mono text-[11px]">{meta.requestId}</dd>
          </div>
        </>
      )}
    </dl>
  );
}
