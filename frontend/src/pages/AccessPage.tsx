/**
 * 接口接入页（AccessPage）。
 *
 * 职责：管理业务系统的接入应用、访问凭证与密钥授权，并提供数据面调用示例：
 * - 应用（app）状态：ACTIVE（运行中）/ SUSPENDED（已停用）/ REVOKED（已吊销）；
 * - 访问凭证（credential）：调用数据面接口的 AccessKeyId + Secret，完整 Secret/Token 仅在创建时返回一次；
 * - 密钥授权（grant）：将 KMS 密钥按 ENCRYPT/DECRYPT/SIGN/VERIFY 中的若干操作授权给应用，仅可勾选密钥自身 purposes 内的操作。
 *
 * 数据来源：api.apps（应用列表，含内嵌凭证与授权）与 api.keys（授权时选择密钥）；
 * 所有写操作成功后统一 invalidate ['apps'] 以重新拉取应用列表。
 *
 * 角色差异：USER 管理自己名下的应用；ADMIN 可管理所有应用（编辑/停用/吊销应用、吊销凭证）；
 * AUDITOR 只读（canManage=false，不请求密钥列表，不显示写操作入口）。
 * 凭证生成与密钥授权编辑仅限应用所有者本人（isOwner 要求非 AUDITOR）。
 *
 * 关键状态：selectedId 当前选中应用；showRevoked 是否显示已吊销应用/凭证；
 * tokenResult 保存刚生成的完整 Token（仅展示一次）；confirm 驱动通用二次确认弹窗。
 */
import {
  CheckSquare,
  Copy,
  Key,
  PencilSimple,
  PlugsConnected,
  Plus,
  Power,
  Prohibit,
  ShieldCheck,
  Trash,
  WarningCircle,
} from '@phosphor-icons/react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type {
  AppCredentialView,
  AppGrantView,
  AppView,
  CredentialSecretResponse,
  KeyView,
} from '../api/types';
import { useAuth } from '../auth';
import { CodeBlock } from '../components/CodeBlock';
import { Field } from '../components/Field';
import { Modal } from '../components/Modal';
import { PageHeader } from '../components/PageHeader';
import { StatusBadge } from '../components/StatusBadge';
import { useToast } from '../components/Toast';
import { formatTime, shortHash } from '../lib/format';

// 新建凭证后用于“只显示一次”弹窗的数据；token 为完整 Bearer Token，secretHint 仅为尾号提示
interface TokenResult {
  appName: string;
  token: string;
  accessKeyId: string;
  secretHint: string;
  note: string | null;
}

// 通用二次确认弹窗的配置；run 在确认后执行，成功后展示 success 文案
interface ConfirmState {
  title: string;
  message: string;
  confirmLabel: string;
  success: string;
  run: () => Promise<void>;
}

// 应用状态中文文案，与 StatusBadge 并存用于详情标题旁补充说明
const APP_STATE_LABELS: Record<string, string> = {
  ACTIVE: '运行中',
  SUSPENDED: '已停用',
  REVOKED: '已吊销',
};

// 页面主组件：左侧应用列表 + 右侧所选应用的详情、凭证、密钥授权与接入示例
export function AccessPage() {
  const { user } = useAuth();
  const toast = useToast();
  const queryClient = useQueryClient();
  // 当前选中的应用；为 null 时默认选中第一个可见应用
  const [selectedId, setSelectedId] = useState<string | null>(null);
  // 各弹窗的开关与目标对象（编辑/授权/凭证/备注）
  const [createOpen, setCreateOpen] = useState(false);
  // 是否在列表中显示已吊销的应用与凭证
  const [showRevoked, setShowRevoked] = useState(false);
  // 新生成凭证的完整 Token，仅在弹窗打开期间存在于内存
  const [tokenResult, setTokenResult] = useState<TokenResult | null>(null);
  const [grantTarget, setGrantTarget] = useState<{ app: AppView; existing?: AppGrantView } | null>(null);
  const [editTarget, setEditTarget] = useState<AppView | null>(null);
  const [credentialTarget, setCredentialTarget] = useState<AppView | null>(null);
  const [noteTarget, setNoteTarget] = useState<{ app: AppView; credential: AppCredentialView } | null>(null);
  // 通用二次确认弹窗，用于吊销应用/凭证等不可恢复操作
  const [confirm, setConfirm] = useState<ConfirmState | null>(null);
  // 确认弹窗提交中的 loading 状态，防止重复触发
  const [busy, setBusy] = useState(false);

  // 应用列表：页面核心数据源，凭证与授权均内嵌在应用对象中
  const appsQuery = useQuery({ queryKey: ['apps'], queryFn: api.apps });
  // ADMIN/USER 可执行写操作，AUDITOR 只读
  const canManage = user?.role === 'ADMIN' || user?.role === 'USER';
  // 密钥列表仅用于授权弹窗；只读角色无需请求
  const keysQuery = useQuery({
    queryKey: ['keys', 'all'],
    queryFn: () => api.keys({ size: 200 }),
    enabled: canManage,
  });

  const apps = appsQuery.data ?? [];
  // 默认隐藏已吊销应用；已选应用被隐藏时回退到第一个可见应用
  const visibleApps = showRevoked ? apps : apps.filter((app) => app.state !== 'REVOKED');
  const selected = visibleApps.find((app) => app.id === selectedId) ?? visibleApps[0] ?? null;
  // 凭证列表遵循相同的显隐规则；activeCredentials 用于“最多 2 个可用”配额判断
  const visibleCredentials = selected
    ? showRevoked
      ? selected.credentials
      : selected.credentials.filter((credential) => credential.state !== 'REVOKED')
    : [];
  const activeCredentials = selected
    ? selected.credentials.filter((credential) => credential.state === 'ACTIVE')
    : [];
  const keys = keysQuery.data?.items ?? [];
  // 仅应用所有者本人可生成凭证和编辑密钥授权
  const isOwner = Boolean(user && selected && user.id === selected.ownerId && user.role !== 'AUDITOR');

  // 刷新应用列表：任何写操作后使 ['apps'] 失效并重新拉取内嵌的凭证与授权
  async function refreshApps() {
    await queryClient.invalidateQueries({ queryKey: ['apps'] });
  }

  // 凭证创建成功回调：关闭表单弹窗，把完整 Token 存入一次性展示弹窗，再刷新列表
  async function onCredentialCreated(app: AppView, result: CredentialSecretResponse) {
    setCredentialTarget(null);
    setTokenResult({
      appName: app.name,
      token: result.token,
      accessKeyId: result.credential.accessKeyId,
      secretHint: result.credential.secretHint,
      note: result.credential.note,
    });
    await refreshApps();
    toast.success('凭证已生成');
  }

  // 启用/停用切换：仅在 ACTIVE 与 SUSPENDED 间切换；停用可恢复，不等于吊销（REVOKED 不可恢复）
  async function toggleState(app: AppView) {
    const nextState = app.state === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
    try {
      await api.updateApp(app.id, { state: nextState });
      await refreshApps();
      toast.success(nextState === 'ACTIVE' ? '应用已启用' : '应用已停用');
    } catch (error) {
      toast.error(errorText(error));
    }
  }

  // 撤销单个密钥授权，直接调用接口而无需二次确认
  async function removeGrant(app: AppView, grant: AppGrantView) {
    try {
      await api.deleteAppGrant(app.id, grant.keyId);
      await refreshApps();
      toast.success('密钥授权已撤销');
    } catch (error) {
      toast.error(errorText(error));
    }
  }

  // 执行确认弹窗中的操作：成功则刷新列表、提示并关闭；失败保留弹窗并显示错误
  async function runConfirm() {
    if (!confirm) return;
    setBusy(true);
    try {
      await confirm.run();
      await refreshApps();
      toast.success(confirm.success);
      setConfirm(null);
    } catch (error) {
      toast.error(errorText(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <PageHeader
        eyebrow="API ACCESS"
        title="接口接入"
        description="将密钥授权给业务系统，通过 REST 接口调用"
        extra={
          /* AUDITOR 只读，不显示创建入口 */
          canManage ? (
            <button
              type="button"
              className="btn btn-primary btn-sm gap-1.5"
              onClick={() => setCreateOpen(true)}
            >
              <Plus size={16} weight="bold" /> 创建应用
            </button>
          ) : null
        }
      />

      {appsQuery.isError ? (
        <div role="alert" className="alert alert-error mb-4 text-sm">
          <WarningCircle size={18} weight="fill" />
          <span>{errorText(appsQuery.error)}</span>
        </div>
      ) : null}

      <div className="grid gap-4 xl:grid-cols-[320px_1fr]">
        <section className="kf-card overflow-hidden">
          <div className="flex flex-col gap-2 border-b border-base-300 px-4 py-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-[15px] font-semibold">
                <PlugsConnected size={18} weight="duotone" className="text-primary" />
                接入应用
              </div>
              <span className="rounded-full border border-base-300 bg-base-200/60 px-2.5 py-0.5 text-[11px] text-base-content/55">
                {visibleApps.length}
              </span>
            </div>
            <label className="flex w-fit cursor-pointer items-center gap-2 text-[11px] text-base-content/55">
              <input
                type="checkbox"
                className="checkbox checkbox-xs"
                checked={showRevoked}
                onChange={(event) => setShowRevoked(event.target.checked)}
              />
              显示已吊销
            </label>
          </div>
          <div className="flex flex-col gap-1.5 p-2.5">
            {appsQuery.isLoading ? (
              <div className="grid place-items-center py-10">
                <span className="loading loading-spinner loading-sm" />
              </div>
            ) : apps.length === 0 ? (
              <div className="flex flex-col items-center gap-2 px-3 py-10 text-center text-base-content/45">
                <PlugsConnected size={28} weight="duotone" />
                <span className="text-sm">尚未创建接入应用</span>
                {canManage ? (
                  <button
                    type="button"
                    className="btn btn-primary btn-sm mt-1 gap-1.5"
                    onClick={() => setCreateOpen(true)}
                  >
                    <Plus size={15} /> 创建应用
                  </button>
                ) : null}
              </div>
            ) : visibleApps.length === 0 ? (
              <div className="flex flex-col items-center gap-2 px-3 py-10 text-center text-base-content/45">
                <Prohibit size={28} weight="duotone" />
                <span className="text-sm">应用均已吊销，勾选“显示已吊销”查看</span>
              </div>
            ) : (
              visibleApps.map((app) => {
                const active = selected?.id === app.id;
                return (
                  <button
                    key={app.id}
                    type="button"
                    onClick={() => setSelectedId(app.id)}
                    className={`flex flex-col gap-1.5 rounded-xl border px-3 py-2.5 text-left transition-colors ${
                      active
                        ? 'border-primary bg-primary/5'
                        : 'border-transparent hover:border-base-300 hover:bg-base-200/50'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="flex min-w-0 items-center gap-2">
                        <span
                          className={`grid h-7 w-7 shrink-0 place-items-center rounded-lg ${
                            active ? 'bg-primary text-primary-content' : 'bg-base-200 text-base-content/55'
                          }`}
                        >
                          <PlugsConnected size={15} weight="duotone" />
                        </span>
                        <span className="truncate text-sm font-semibold">{app.name}</span>
                      </span>
                      <StatusBadge value={app.state} />
                    </div>
                    <div className="flex items-center gap-3 pl-9 text-[11px] text-base-content/45">
                      <span>{app.grants.length} 把密钥</span>
                      <span>
                        {app.credentials.filter((item) => item.state === 'ACTIVE').length} 个可用凭证
                      </span>
                    </div>
                  </button>
                );
              })
            )}
          </div>
        </section>

        {selected ? (
          <div className="flex min-w-0 flex-col gap-4">
            <section className="kf-card p-4 sm:p-5">
              <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                <div className="min-w-0">
                  <div className="mb-1 flex flex-wrap items-center gap-2">
                    <h2 className="truncate text-lg font-semibold">{selected.name}</h2>
                    <StatusBadge value={selected.state} />
                    {APP_STATE_LABELS[selected.state] ? (
                      <span className="text-xs text-base-content/45">{APP_STATE_LABELS[selected.state]}</span>
                    ) : null}
                  </div>
                  <p className="text-sm text-base-content/55">{selected.description || '未填写应用说明'}</p>
                  <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-[11px] text-base-content/45">
                    <span>
                      所有者{' '}
                      <span className="font-medium text-base-content/65">
                        {selected.ownerUsername ?? shortHash(selected.ownerId)}
                      </span>
                    </span>
                    <span>创建于 {formatTime(selected.createdAt)}</span>
                  </div>
                </div>
                {canManage && selected.state !== 'REVOKED' ? (
                  <div className="flex flex-wrap items-center gap-1.5">
                    {/* 管理员代操作入口：可编辑信息、停用/启用或吊销任意未吊销应用 */}
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm gap-1.5"
                      onClick={() => setEditTarget(selected)}
                    >
                      <PencilSimple size={15} /> 编辑信息
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm gap-1.5"
                      onClick={() => toggleState(selected)}
                    >
                      <Power size={15} />
                      {selected.state === 'ACTIVE' ? '停用' : '启用'}
                    </button>
                    {/* 吊销不可恢复：确认后后端会拒绝该应用的全部调用 */}
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm gap-1.5 text-error"
                      onClick={() =>
                        setConfirm({
                          title: `吊销应用 ${selected.name}`,
                          message: '吊销后全部凭证立即失效，业务调用会被拒绝，且不可恢复。',
                          confirmLabel: '确认吊销应用',
                          success: '应用已吊销',
                          run: () => api.revokeApp(selected.id).then(() => undefined),
                        })
                      }
                    >
                      <Prohibit size={16} /> 吊销应用
                    </button>
                  </div>
                ) : null}
              </div>
            </section>

            <section className="kf-card overflow-hidden">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-base-300 px-4 py-3">
                <div className="flex items-center gap-2 text-[15px] font-semibold">
                  <ShieldCheck size={18} weight="duotone" className="text-primary" />
                  访问凭证
                  <span className="text-xs font-normal text-base-content/45">
                    {activeCredentials.length} / 2 个可用
                  </span>
                </div>
                {/* 仅所有者且应用处于 ACTIVE 时可生成凭证，最多保留 2 个可用凭证 */}
                {isOwner && selected.state === 'ACTIVE' ? (
                  <button
                    type="button"
                    className="btn btn-primary btn-sm gap-1.5"
                    disabled={activeCredentials.length >= 2}
                    onClick={() => setCredentialTarget(selected)}
                  >
                    <Plus size={15} /> 生成凭证
                  </button>
                ) : null}
              </div>
              <div className="overflow-x-auto">
                <table className="table kf-table table-sm">
                  <thead>
                    <tr>
                      <th>AccessKeyId</th>
                      <th>备注</th>
                      <th>密钥提示</th>
                      <th>状态</th>
                      <th>最近使用</th>
                      <th>创建时间</th>
                      <th />
                    </tr>
                  </thead>
                  <tbody>
                    {visibleCredentials.length === 0 ? (
                      <tr>
                        <td colSpan={7} className="py-8 text-center text-sm text-base-content/45">
                          {selected.credentials.length === 0 ? '暂无凭证' : '已吊销凭证已隐藏'}
                        </td>
                      </tr>
                    ) : (
                      visibleCredentials.map((credential) => (
                        <tr key={credential.id} className="hover:bg-base-200/50">
                          <td className="font-mono text-xs">{credential.accessKeyId}</td>
                          <td className="max-w-[200px] text-xs text-base-content/65">
                            {credential.note ? (
                              <span className="break-words">{credential.note}</span>
                            ) : (
                              <span className="text-base-content/35">—</span>
                            )}
                          </td>
                          <td className="font-mono text-xs text-base-content/55">
                            ····{credential.secretHint}
                          </td>
                          <td>
                            <StatusBadge value={credential.state} />
                          </td>
                          <td className="whitespace-nowrap text-xs text-base-content/55">
                            {formatTime(credential.lastUsedAt)}
                          </td>
                          <td className="whitespace-nowrap text-xs text-base-content/55">
                            {formatTime(credential.createdAt)}
                          </td>
                          <td>
                            {/* 仅 ACTIVE 凭证可编辑备注或吊销 */}
                            {canManage && credential.state === 'ACTIVE' ? (
                              <div className="flex items-center gap-1">
                                <span className="tooltip tooltip-top" data-tip="编辑备注">
                                  <button
                                    type="button"
                                    className="btn btn-circle btn-ghost btn-sm"
                                    aria-label={`编辑凭证备注 ${credential.accessKeyId}`}
                                    onClick={() => setNoteTarget({ app: selected, credential })}
                                  >
                                    <PencilSimple size={15} />
                                  </button>
                                </span>
                                <span className="tooltip tooltip-left" data-tip="吊销凭证">
                                  <button
                                    type="button"
                                    className="btn btn-circle btn-ghost btn-sm text-error"
                                    aria-label={`吊销凭证 ${credential.accessKeyId}`}
                                    onClick={() =>
                                      setConfirm({
                                        title: `吊销凭证 ${credential.accessKeyId}`,
                                        message: '吊销后使用该凭证的业务系统会立即收到 401，且不可恢复。',
                                        confirmLabel: '确认吊销',
                                        success: '凭证已吊销',
                                        run: () =>
                                          api
                                            .revokeAppCredential(selected.id, credential.id)
                                            .then(() => undefined),
                                      })
                                    }
                                  >
                                    <Trash size={16} />
                                  </button>
                                </span>
                              </div>
                            ) : null}
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </section>

            <section className="kf-card overflow-hidden">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-base-300 px-4 py-3">
                <div className="flex items-center gap-2 text-[15px] font-semibold">
                  <Key size={18} weight="duotone" className="text-primary" />
                  密钥授权
                </div>
                {/* 仅所有者可授权密钥；已吊销应用不允许变更授权 */}
                {isOwner && selected.state !== 'REVOKED' ? (
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm gap-1.5"
                    onClick={() => setGrantTarget({ app: selected })}
                  >
                    <CheckSquare size={15} /> 授权密钥
                  </button>
                ) : null}
              </div>
              <div className="overflow-x-auto">
                <table className="table kf-table table-sm">
                  <thead>
                    <tr>
                      <th>密钥</th>
                      <th>算法</th>
                      <th>允许操作</th>
                      <th>授权时间</th>
                      <th />
                    </tr>
                  </thead>
                  <tbody>
                    {selected.grants.length === 0 ? (
                      <tr>
                        <td colSpan={5} className="py-8 text-center text-sm text-base-content/45">
                          尚未授权密钥
                        </td>
                      </tr>
                    ) : (
                      selected.grants.map((grant) => (
                        <tr key={grant.keyId} className="hover:bg-base-200/50">
                          <td>
                            <div className="flex flex-col gap-0.5">
                              <span className="font-semibold">{grant.keyName}</span>
                              <span className="font-mono text-[11px] text-base-content/45">
                                {shortHash(grant.keyId, 16)}
                              </span>
                            </div>
                          </td>
                          <td className="font-mono text-xs">{grant.algorithm}</td>
                          <td>
                            <div className="flex flex-wrap gap-1">
                              {grant.permissions.map((permission) => (
                                <span
                                  key={permission}
                                  className="badge badge-outline badge-sm font-mono text-[10px]"
                                >
                                  {permission}
                                </span>
                              ))}
                            </div>
                          </td>
                          <td className="whitespace-nowrap text-xs text-base-content/55">
                            {formatTime(grant.createdAt)}
                          </td>
                          <td>
                            {/* 仅所有者可编辑或撤销密钥授权 */}
                            {isOwner && selected.state !== 'REVOKED' ? (
                              <div className="flex items-center gap-1">
                                <span className="tooltip tooltip-top" data-tip="编辑授权">
                                  <button
                                    type="button"
                                    className="btn btn-circle btn-ghost btn-sm"
                                    aria-label={`编辑密钥授权 ${grant.keyName}`}
                                    onClick={() => setGrantTarget({ app: selected, existing: grant })}
                                  >
                                    <CheckSquare size={16} />
                                  </button>
                                </span>
                                <span className="tooltip tooltip-top" data-tip="撤销授权">
                                  <button
                                    type="button"
                                    className="btn btn-circle btn-ghost btn-sm text-error"
                                    aria-label={`撤销密钥授权 ${grant.keyName}`}
                                    onClick={() => removeGrant(selected, grant)}
                                  >
                                    <Trash size={16} />
                                  </button>
                                </span>
                              </div>
                            ) : null}
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </section>

            <IntegrationPanel app={selected} />
          </div>
        ) : (
          <section className="kf-card grid min-h-72 place-items-center p-6 text-center">
            <div className="flex flex-col items-center gap-2 text-base-content/45">
              <PlugsConnected size={34} weight="duotone" />
              <p className="text-sm">选择或创建一个接入应用后查看接入信息</p>
            </div>
          </section>
        )}
      </div>

      <CreateAppModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={async (app) => {
          setCreateOpen(false);
          setSelectedId(app.id);
          await refreshApps();
          toast.success('接入应用已创建');
        }}
      />

      {/* 用 key 强制重新挂载，保证每次打开或切换授权目标时重置弹窗内表单状态 */}
      <GrantModal
        key={grantTarget ? `${grantTarget.app.id}-${grantTarget.existing?.keyId ?? 'new'}` : 'none'}
        target={grantTarget}
        keys={keys}
        onClose={() => setGrantTarget(null)}
        onDone={async () => {
          setGrantTarget(null);
          await refreshApps();
          toast.success('密钥授权已保存');
        }}
      />

      {editTarget ? (
        <EditAppModal
          app={editTarget}
          onClose={() => setEditTarget(null)}
          onSaved={async () => {
            setEditTarget(null);
            await refreshApps();
            toast.success('应用信息已更新');
          }}
        />
      ) : null}

      {credentialTarget ? (
        <CreateCredentialModal
          target={credentialTarget}
          onClose={() => setCredentialTarget(null)}
          onCreated={(result) => onCredentialCreated(credentialTarget, result)}
        />
      ) : null}

      {noteTarget ? (
        <CredentialNoteModal
          target={noteTarget}
          onClose={() => setNoteTarget(null)}
          onSaved={async () => {
            setNoteTarget(null);
            await refreshApps();
            toast.success('凭证备注已更新');
          }}
        />
      ) : null}

      {/* 完整 Token 一次性展示弹窗：关闭后无法再次查看，仅保留 secretHint 供识别 */}
      <Modal
        open={Boolean(tokenResult)}
        title="凭证已生成"
        onClose={() => setTokenResult(null)}
        footer={
          <button type="button" className="btn btn-primary btn-sm" onClick={() => setTokenResult(null)}>
            我已保存
          </button>
        }
      >
        {tokenResult ? (
          <div className="flex flex-col gap-4">
            <div role="alert" className="alert alert-warning py-2.5 text-xs">
              <WarningCircle size={16} weight="fill" />
              <span>完整凭证只显示这一次，关闭后无法再次查看；请立即复制并安全保存。</span>
            </div>
            <div className="text-xs text-base-content/55">
              应用 <span className="font-semibold text-base-content/80">{tokenResult.appName}</span> 的
              AccessKeyId 为 <span className="font-mono">{tokenResult.accessKeyId}</span>
              {tokenResult.note ? (
                <div className="mt-1">
                  备注 <span className="text-base-content/80">{tokenResult.note}</span>
                </div>
              ) : null}
            </div>
            <CodeBlock label="Access Token" value={tokenResult.token} minHeight={70} />
            <p className="text-[11px] leading-relaxed text-base-content/45">
              后续调用数据面接口时携带请求头
              <span className="font-mono text-base-content/65"> Authorization: Bearer {'<token>'}</span>
            </p>
          </div>
        ) : null}
      </Modal>

      {/* 通用二次确认弹窗：busy 期间禁用关闭与确认按钮，避免重复提交 */}
      <Modal
        open={Boolean(confirm)}
        title={confirm?.title ?? ''}
        onClose={() => (busy ? undefined : setConfirm(null))}
        footer={
          <>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              disabled={busy}
              onClick={() => setConfirm(null)}
            >
              取消
            </button>
            <button type="button" className="btn btn-error btn-sm" disabled={busy} onClick={runConfirm}>
              {busy ? <span className="loading loading-spinner loading-xs" /> : null}
              {confirm?.confirmLabel}
            </button>
          </>
        }
      >
        <p className="text-sm leading-relaxed text-base-content/70">{confirm?.message}</p>
      </Modal>
    </>
  );
}

/**
 * 编辑应用信息弹窗。
 * props：app 待编辑应用；onClose 关闭弹窗；onSaved 保存成功后由父组件刷新列表并提示。
 * 说明留空会以空字符串提交，用于清除已有说明。
 */
function EditAppModal({
  app,
  onClose,
  onSaved,
}: {
  app: AppView;
  onClose: () => void;
  onSaved: () => Promise<void>;
}) {
  const [name, setName] = useState(app.name);
  const [description, setDescription] = useState(app.description ?? '');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function submit() {
    if (!name.trim()) {
      setError('请输入应用名称');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await api.updateApp(app.id, {
        name: name.trim(),
        description: description.trim(),
      });
      await onSaved();
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open
      title="编辑应用信息"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose}>
            取消
          </button>
          <button type="button" className="btn btn-primary btn-sm" disabled={submitting} onClick={submit}>
            {submitting ? <span className="loading loading-spinner loading-xs" /> : null}
            保存
          </button>
        </>
      }
    >
      <form
        className="flex flex-col gap-4"
        onSubmit={(event) => {
          event.preventDefault();
          submit();
        }}
      >
        <Field label="应用名称" htmlFor="edit-app-name">
          <input
            id="edit-app-name"
            className="input input-bordered w-full"
            maxLength={64}
            value={name}
            onChange={(event) => {
              setName(event.target.value);
              setError(null);
            }}
          />
        </Field>
        <Field label="说明（可选）" htmlFor="edit-app-description" hint="留空可清除说明">
          <textarea
            id="edit-app-description"
            className="textarea textarea-bordered w-full"
            rows={3}
            maxLength={200}
            value={description}
            onChange={(event) => setDescription(event.target.value)}
          />
        </Field>
        {error ? (
          <div role="alert" className="alert alert-error py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>{error}</span>
          </div>
        ) : null}
      </form>
    </Modal>
  );
}

/**
 * 生成访问凭证弹窗。
 * props：target 所属应用；onCreated 接收后端返回的 CredentialSecretResponse（含只返回一次的完整 token）。
 * 备注为空时提交 null。
 */
function CreateCredentialModal({
  target,
  onClose,
  onCreated,
}: {
  target: AppView;
  onClose: () => void;
  onCreated: (result: CredentialSecretResponse) => Promise<void>;
}) {
  const [note, setNote] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function submit() {
    setSubmitting(true);
    setError(null);
    try {
      const result = await api.createAppCredential(target.id, note.trim() || null);
      await onCreated(result);
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open
      title="生成访问凭证"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose}>
            取消
          </button>
          <button type="button" className="btn btn-primary btn-sm" disabled={submitting} onClick={submit}>
            {submitting ? <span className="loading loading-spinner loading-xs" /> : <Plus size={15} />}
            生成凭证
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        <p className="text-xs text-base-content/55">
          为应用 <span className="font-semibold text-base-content/80">{target.name}</span> 生成新的访问凭证；
          完整 Token 只显示一次。
        </p>
        <Field label="备注（可选）" htmlFor="credential-create-note" hint="用于区分业务用途，最多 200 个字符">
          <input
            id="credential-create-note"
            className="input input-bordered w-full"
            maxLength={200}
            placeholder="例如：生产归档服务 · 2026 轮换"
            value={note}
            onChange={(event) => {
              setNote(event.target.value);
              setError(null);
            }}
          />
        </Field>
        {error ? (
          <div role="alert" className="alert alert-error py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>{error}</span>
          </div>
        ) : null}
      </div>
    </Modal>
  );
}

/**
 * 编辑凭证备注弹窗。
 * props：target 包含所属应用与目标凭证；只修改备注，不涉及 Secret。
 */
function CredentialNoteModal({
  target,
  onClose,
  onSaved,
}: {
  target: { app: AppView; credential: AppCredentialView };
  onClose: () => void;
  onSaved: () => Promise<void>;
}) {
  const [note, setNote] = useState(target.credential.note ?? '');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function submit() {
    setSubmitting(true);
    setError(null);
    try {
      await api.updateAppCredentialNote(target.app.id, target.credential.id, note.trim() || null);
      await onSaved();
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open
      title="编辑凭证备注"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose}>
            取消
          </button>
          <button type="button" className="btn btn-primary btn-sm" disabled={submitting} onClick={submit}>
            {submitting ? <span className="loading loading-spinner loading-xs" /> : null}
            保存备注
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        <p className="text-xs text-base-content/55">
          凭证 <span className="font-mono text-base-content/80">{target.credential.accessKeyId}</span>
        </p>
        <Field label="备注" htmlFor="credential-edit-note" hint="最多 200 个字符，留空可清除备注">
          <input
            id="credential-edit-note"
            className="input input-bordered w-full"
            maxLength={200}
            placeholder="例如：生产归档服务 · 2026 轮换"
            value={note}
            onChange={(event) => {
              setNote(event.target.value);
              setError(null);
            }}
          />
        </Field>
        {error ? (
          <div role="alert" className="alert alert-error py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>{error}</span>
          </div>
        ) : null}
      </div>
    </Modal>
  );
}

/**
 * 数据面调用示例面板。
 * 根据当前站点 origin 拼出 API Base，并用应用首个已授权密钥（无授权时用占位符）生成 curl 示例。
 */
function IntegrationPanel({ app }: { app: AppView }) {
  const baseUrl = typeof window === 'undefined' ? '/api/v1' : `${window.location.origin}/api/v1`;
  const keyId = app.grants[0]?.keyId ?? '<keyId>';
  const curl = `curl -X POST ${baseUrl}/crypto/encrypt \\
  -H "Authorization: Bearer kf_<accessKeyId>.<secret>" \\
  -H "Content-Type: application/json" \\
  -H "X-Request-Id: demo-request-1" \\
  -d '{"keyId":"${keyId}","plaintext":"aGVsbG8="}'`;

  return (
    <section className="kf-card p-4 sm:p-5">
      <div className="mb-3 flex items-center gap-2">
        <Copy size={17} weight="duotone" className="text-primary" />
        <h2 className="text-[15px] font-semibold">调用示例</h2>
      </div>
      <div className="mb-3 grid gap-2 text-xs sm:grid-cols-2">
        <div className="rounded-xl border border-base-300 bg-base-200/40 px-3 py-2">
          <div className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
            API Base
          </div>
          <div className="mt-0.5 break-all font-mono text-[11px]">{baseUrl}</div>
        </div>
        <div className="rounded-xl border border-base-300 bg-base-200/40 px-3 py-2">
          <div className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
            数据面接口
          </div>
          <div className="mt-0.5 break-all font-mono text-[11px]">
            POST /crypto/{'{encrypt|decrypt|sign|verify}'}
          </div>
        </div>
      </div>
      <CodeBlock label="curl · 加密示例" value={curl} minHeight={120} />
      <p className="mt-2 text-[11px] text-base-content/45">
        请求体 payload 使用标准 Base64；解密/验签分别传入 envelope / signature；调用需匹配已授权的操作。
      </p>
    </section>
  );
}

/**
 * 创建接入应用弹窗。
 * props：open 控制显示；onCreated 在 api.createApp 成功后接收新应用，由父组件选中并刷新列表。
 */
function CreateAppModal({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: (app: AppView) => Promise<void>;
}) {
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function submit() {
    if (!name.trim()) {
      setError('请输入应用名称');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const app = await api.createApp({ name: name.trim(), description: description.trim() });
      setName('');
      setDescription('');
      await onCreated(app);
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={open}
      title="创建接入应用"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose}>
            取消
          </button>
          <button type="button" className="btn btn-primary btn-sm" disabled={submitting} onClick={submit}>
            {submitting ? <span className="loading loading-spinner loading-xs" /> : <Plus size={15} />}
            创建
          </button>
        </>
      }
    >
      <form
        className="flex flex-col gap-4"
        onSubmit={(event) => {
          event.preventDefault();
          submit();
        }}
      >
        <Field label="应用名称" htmlFor="app-name" hint="用于标识调用 KMS 的业务系统">
          <input
            id="app-name"
            className="input input-bordered w-full"
            placeholder="例如 archive-service"
            value={name}
            onChange={(event) => {
              setName(event.target.value);
              setError(null);
            }}
          />
        </Field>
        <Field label="说明（可选）" htmlFor="app-description">
          <textarea
            id="app-description"
            className="textarea textarea-bordered w-full"
            rows={3}
            placeholder="业务用途、负责人等"
            value={description}
            onChange={(event) => setDescription(event.target.value)}
          />
        </Field>
        {error ? (
          <div role="alert" className="alert alert-error py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>{error}</span>
          </div>
        ) : null}
      </form>
    </Modal>
  );
}

/**
 * 密钥授权弹窗（新建或编辑）。
 * props：target 含应用与可选 existing 授权；keys 为当前用户可见的密钥列表；onDone 保存成功后刷新并关闭。
 * 规则：
 * - 可选密钥仅限应用所有者名下且状态为 ACTIVE 的密钥；
 * - 允许操作只在所选密钥的 purposes 内勾选，确保授权权限与密钥用途匹配；
 * - 编辑时回填已有权限，新建时默认勾选密钥全部 purposes；
 * - 新授权优先选中尚未授权的密钥。
 */
function GrantModal({
  target,
  keys,
  onClose,
  onDone,
}: {
  target: { app: AppView; existing?: AppGrantView } | null;
  keys: KeyView[];
  onClose: () => void;
  onDone: () => Promise<void>;
}) {
  // 只能授权给应用所有者名下的 ACTIVE 密钥
  const availableKeys = target
    ? keys.filter((key) => key.ownerId === target.app.ownerId && key.state === 'ACTIVE')
    : [];
  // 初始密钥：编辑时固定为原密钥；新建时优先未授权密钥，否则回退首个可用密钥
  const initialKey =
    target?.existing?.keyId ??
    availableKeys.find((key) => !target?.app.grants.some((grant) => grant.keyId === key.id))?.id ??
    availableKeys[0]?.id ??
    '';
  const [keyId, setKeyId] = useState(initialKey);
  // 初始权限集合：编辑沿用已有权限；新建默认取初始密钥的全部 purposes
  const [permissions, setPermissions] = useState<string[]>(() => {
    if (!target) return [];
    if (target.existing) return target.existing.permissions;
    return availableKeys.find((key) => key.id === initialKey)?.purposes ?? [];
  });
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  if (!target) return null;

  const appId = target.app.id;
  const selectedKey = availableKeys.find((key) => key.id === keyId);
  const keyPurposes = selectedKey?.purposes ?? [];

  // 切换密钥时重置权限：优先沿用该密钥已有授权，否则使用其全部 purposes
  function changeKey(nextId: string) {
    setKeyId(nextId);
    setError(null);
    const existingGrant = target?.app.grants.find((grant) => grant.keyId === nextId);
    const key = availableKeys.find((item) => item.id === nextId);
    setPermissions(existingGrant?.permissions ?? key?.purposes ?? []);
  }

  // 勾选/取消单个操作权限
  function togglePermission(permission: string, checked: boolean) {
    setPermissions((current) =>
      checked ? [...new Set([...current, permission])] : current.filter((item) => item !== permission),
    );
    setError(null);
  }

  // 提交授权：必须选择密钥且至少勾选一个操作，调用 putAppGrant 覆盖保存
  async function submit() {
    if (!keyId) {
      setError('请选择密钥');
      return;
    }
    if (permissions.length === 0) {
      setError('至少选择一个允许操作');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await api.putAppGrant(appId, keyId, permissions);
      await onDone();
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={Boolean(target)}
      title={target.existing ? '编辑密钥授权' : '授权密钥'}
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose}>
            取消
          </button>
          <button
            type="button"
            className="btn btn-primary btn-sm"
            disabled={submitting || availableKeys.length === 0}
            onClick={submit}
          >
            {submitting ? <span className="loading loading-spinner loading-xs" /> : null}
            保存授权
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        {availableKeys.length === 0 ? (
          <div role="note" className="alert alert-info py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>该应用所有者暂无 ACTIVE 密钥，请先创建密钥</span>
          </div>
        ) : (
          <>
            <Field label="密钥" htmlFor="grant-key">
              <select
                id="grant-key"
                className="select select-bordered w-full"
                value={keyId}
                onChange={(event) => changeKey(event.target.value)}
              >
                {availableKeys.map((key) => (
                  <option key={key.id} value={key.id}>
                    {target.app.grants.some((grant) => grant.keyId === key.id) ? '已授权 · ' : ''}
                    {key.name} · {key.algorithm}
                  </option>
                ))}
              </select>
            </Field>
            {/* 选项来自密钥 purposes，天然限制在密钥允许的操作范围内 */}
            <Field label="允许操作" hint="只能选择密钥自身用途内的操作">
              <div className="flex flex-wrap gap-4 pt-1">
                {keyPurposes.map((permission) => (
                  <label key={permission} className="flex cursor-pointer items-center gap-2 text-sm">
                    <input
                      type="checkbox"
                      className="checkbox checkbox-primary checkbox-sm"
                      checked={permissions.includes(permission)}
                      onChange={(event) => togglePermission(permission, event.target.checked)}
                    />
                    <span className="font-mono text-xs">{permission}</span>
                  </label>
                ))}
              </div>
            </Field>
            {error ? (
              <div role="alert" className="alert alert-error py-2.5 text-xs">
                <WarningCircle size={16} weight="fill" />
                <span>{error}</span>
              </div>
            ) : null}
          </>
        )}
      </div>
    </Modal>
  );
}
