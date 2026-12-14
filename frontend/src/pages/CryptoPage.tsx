import { useQuery } from '@tanstack/react-query';
import { Alert, App as AntApp, Button, Card, Descriptions, Input, Select, Tabs, Typography } from 'antd';
import { useEffect, useMemo, useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { CryptoMeta, KeyView, SignMeta } from '../api/types';
import { useAuth } from '../auth';
import { CodeBlock } from '../components/CodeBlock';
import { PageHeader } from '../components/PageHeader';
import { base64ToText, textToBase64 } from '../lib/base64';
import { formatBytes } from '../lib/format';

type TabKey = 'encrypt' | 'decrypt' | 'sign' | 'verify';

interface OutputState {
  text: string;
  meta?: CryptoMeta | SignMeta;
  valid?: boolean;
}

export function CryptoPage() {
  const { user } = useAuth();
  const { message } = AntApp.useApp();
  const [tab, setTab] = useState<TabKey>('encrypt');
  const [keyId, setKeyId] = useState<string>();
  const [input, setInput] = useState('');
  const [aad, setAad] = useState('');
  const [signature, setSignature] = useState('');
  const [output, setOutput] = useState<OutputState>({ text: '' });
  const [error, setError] = useState<string | null>(null);
  const [running, setRunning] = useState(false);

  const keys = useQuery({ queryKey: ['keys', 'crypto'], queryFn: () => api.keys({ size: 200 }) });

  const options = useMemo(() => {
    const items = (keys.data?.items ?? []).filter((key) => key.state === 'ACTIVE');
    if (tab === 'encrypt' || tab === 'decrypt') {
      return items.filter((key) => key.type === 'SYMMETRIC' && key.purposes.includes('DECRYPT'));
    }
    return items.filter((key) => key.type === 'ASYMMETRIC' && key.purposes.includes('VERIFY'));
  }, [keys.data, tab]);

  useEffect(() => {
    if (!options.some((key) => key.id === keyId)) {
      setKeyId(options[0]?.id);
    }
  }, [keyId, options]);

  const selectedKey = options.find((key) => key.id === keyId);

  async function execute() {
    setRunning(true);
    setError(null);
    try {
      if (tab === 'encrypt') {
        if (!keyId) throw new Error('请选择密钥');
        const result = await api.encrypt({
          keyId,
          plaintext: textToBase64(input),
          aad: aad ? textToBase64(aad) : undefined,
        });
        setOutput({ text: result.envelope, meta: result.meta });
        message.success('加密完成');
      } else if (tab === 'decrypt') {
        const result = await api.decrypt({
          envelope: input.trim(),
          aad: aad ? textToBase64(aad) : undefined,
        });
        setOutput({
          text: base64ToText(result.plaintext),
          meta: result.meta,
        });
        message.success('解密完成');
      } else if (tab === 'sign') {
        if (!keyId) throw new Error('请选择密钥');
        const result = await api.sign({ keyId, message: textToBase64(input) });
        setOutput({ text: result.signature, meta: result.meta });
        message.success('签名完成');
      } else {
        if (!keyId) throw new Error('请选择密钥');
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
        if (result.valid) {
          message.success('验签通过');
        } else {
          message.warning('验签失败：签名或消息不匹配');
        }
      }
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setRunning(false);
    }
  }

  const labels: Record<TabKey, { input: string; placeholder: string; action: string }> = {
    encrypt: { input: '明文', placeholder: '输入待加密文本，空串也可加密', action: '执行加密' },
    decrypt: { input: '信封 Base64', placeholder: '粘贴 KFEN 信封 Base64', action: '执行解密' },
    sign: { input: '消息', placeholder: '输入待签名消息', action: '执行签名' },
    verify: { input: '消息', placeholder: '输入原始消息', action: '执行验签' },
  };

  return (
    <>
      <PageHeader
        eyebrow="CRYPTO WORKBENCH"
        title="密码运算台"
        description="加解密/签名验签由服务端调用 SM4-GCM 与 SM2-SM3；浏览器只接触信封、签名与元数据。"
      />

      <Alert
        type="info"
        showIcon
        className="kf-role-note"
        message={`当前会话 ${user?.username} · 仅显示 ACL 授予且状态 ACTIVE 的密钥。`}
      />

      {keys.isError ? <Alert type="error" showIcon message={errorText(keys.error)} /> : null}

      <Card variant="borderless">
        <Tabs
          activeKey={tab}
          onChange={(value) => {
            setTab(value as TabKey);
            setOutput({ text: '' });
            setError(null);
          }}
          items={[
            { key: 'encrypt', label: '加密' },
            { key: 'decrypt', label: '解密' },
            { key: 'sign', label: '签名' },
            { key: 'verify', label: '验签' },
          ]}
        />

        <div className="kf-crypto-grid">
          <div>
            {tab !== 'decrypt' ? (
              <div className="kf-field">
                <Typography.Text strong>密钥</Typography.Text>
                <Select
                  style={{ width: '100%' }}
                  value={keyId}
                  onChange={setKeyId}
                  loading={keys.isLoading}
                  placeholder="选择可用密钥"
                  options={options.map((key: KeyView) => ({
                    value: key.id,
                    label: `${key.name} · ${key.algorithm} · v${key.activeVersion}`,
                  }))}
                />
                <Typography.Text type="secondary" className="kf-small">
                  {selectedKey
                    ? `用途 ${selectedKey.purposes.join(', ')} · ACL 由服务端再次判定`
                    : '没有可用密钥，请联系管理员授予 ACL'}
                </Typography.Text>
              </div>
            ) : (
              <Alert
                type="info"
                showIcon
                message="解密从信封头读取 keyId 与版本；需要该密钥的 DECRYPT 权限。"
              />
            )}

            {tab === 'encrypt' || tab === 'decrypt' ? (
              <div className="kf-field">
                <Typography.Text strong>AAD（可选）</Typography.Text>
                <Input
                  value={aad}
                  onChange={(event) => setAad(event.target.value)}
                  placeholder="例如 archive-2026；缺失或错误会触发 KF-3002"
                />
              </div>
            ) : null}

            <div className="kf-field">
              <Typography.Text strong>{labels[tab].input}</Typography.Text>
              <Input.TextArea
                rows={7}
                value={input}
                onChange={(event) => setInput(event.target.value)}
                placeholder={labels[tab].placeholder}
              />
            </div>

            {tab === 'verify' ? (
              <div className="kf-field">
                <Typography.Text strong>签名 Base64</Typography.Text>
                <Input.TextArea
                  rows={3}
                  value={signature}
                  onChange={(event) => setSignature(event.target.value)}
                  placeholder="粘贴 SM2 DER 签名 Base64"
                />
              </div>
            ) : null}

            {error ? <Alert type="error" showIcon message={error} className="kf-form-error" /> : null}

            <Button type="primary" loading={running} onClick={execute} block>
              {labels[tab].action}
            </Button>

            <Typography.Paragraph type="secondary" className="kf-hint">
              摘要：信封固定 59 B 开销；单请求明文/消息 ≤ 1 MiB；AAD ≤ 4 KiB。验签失败返回 200 + valid=false。
            </Typography.Paragraph>
          </div>

          <div>
            <CodeBlock
              value={output.text}
              label={tab === 'encrypt' ? '信封 Base64' : tab === 'sign' ? '签名 Base64' : '输出'}
            />
            {output.valid !== undefined ? (
              <Alert
                type={output.valid ? 'success' : 'warning'}
                showIcon
                message={output.valid ? '签名有效' : '签名无效'}
                className="kf-form-error"
              />
            ) : null}
            {output.meta ? <MetaPanel meta={output.meta} /> : null}
          </div>
        </div>
      </Card>
    </>
  );
}

function MetaPanel({ meta }: { meta: CryptoMeta | SignMeta }) {
  const isSign = 'messageDigest' in meta;
  return (
    <Descriptions size="small" column={1} bordered className="kf-meta">
      <Descriptions.Item label="keyId">
        <Typography.Text className="kf-mono kf-small">{meta.keyId}</Typography.Text>
      </Descriptions.Item>
      <Descriptions.Item label="密钥版本">v{meta.keyVersion}</Descriptions.Item>
      <Descriptions.Item label="算法">{isSign ? meta.alg : meta.alg}</Descriptions.Item>
      {isSign ? (
        <>
          <Descriptions.Item label="消息摘要">
            <Typography.Text className="kf-mono kf-small">{meta.messageDigest}</Typography.Text>
          </Descriptions.Item>
          <Descriptions.Item label="用户 ID">{meta.userId}</Descriptions.Item>
        </>
      ) : (
        <>
          <Descriptions.Item label="明文字节">{formatBytes(meta.plaintextBytes)}</Descriptions.Item>
          <Descriptions.Item label="信封字节">{formatBytes(meta.envelopeBytes)}</Descriptions.Item>
          <Descriptions.Item label="requestId">
            <Typography.Text className="kf-mono kf-small">{meta.requestId}</Typography.Text>
          </Descriptions.Item>
        </>
      )}
    </Descriptions>
  );
}
