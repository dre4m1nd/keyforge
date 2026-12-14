import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert,
  App as AntApp,
  Button,
  Card,
  Checkbox,
  Descriptions,
  Form,
  Input,
  Modal,
  Select,
  Space,
  Table,
  Tabs,
  Tag,
  Typography,
} from 'antd';
import { useEffect, useMemo, useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { CryptoMeta, KeyView, SignMeta } from '../api/types';
import { useAuth } from '../auth';
import { CodeBlock } from '../components/CodeBlock';
import { PageHeader } from '../components/PageHeader';
import { StateTag } from '../components/StateTag';
import { base64ToText, textToBase64 } from '../lib/base64';
import { formatBytes, formatTime, shortHash } from '../lib/format';

export function ConsolePage() {
  const { user } = useAuth();
  if (user?.role === 'USER') {
    return <CryptoPanel />;
  }
  return <KeysPanel canManage={user?.role === 'ADMIN'} />;
}

function KeysPanel({ canManage }: { canManage: boolean }) {
  const queryClient = useQueryClient();
  const { message } = AntApp.useApp();
  const [createOpen, setCreateOpen] = useState(false);
  const [action, setAction] = useState<{ kind: 'revoke' | 'destroy'; key: KeyView } | null>(null);
  const [search, setSearch] = useState('');
  const [stateFilter, setStateFilter] = useState('ALL');
  const keys = useQuery({ queryKey: ['keys', 'list'], queryFn: () => api.keys({ size: 200 }) });

  const items = (keys.data?.items ?? []).filter((key) => {
    const term = search.trim().toLowerCase();
    const matchSearch =
      !term ||
      key.name.toLowerCase().includes(term) ||
      key.algorithm.toLowerCase().includes(term) ||
      key.id.toLowerCase().includes(term);
    return (stateFilter === 'ALL' || key.state === stateFilter) && matchSearch;
  });

  const columns = [
    {
      title: '名称',
      dataIndex: 'name',
      render: (_: string, key: KeyView) => (
        <Space direction="vertical" size={2}>
          <Typography.Text strong>{key.name}</Typography.Text>
          <Typography.Text type="secondary" className="kf-mono kf-small">
            {key.id}
          </Typography.Text>
        </Space>
      ),
    },
    {
      title: '类型 / 算法',
      dataIndex: 'type',
      width: 170,
      render: (_: string, key: KeyView) => `${key.type} · ${key.algorithm}`,
    },
    {
      title: '用途',
      dataIndex: 'purposes',
      width: 200,
      render: (values: string[]) => (
        <Space wrap size={4}>
          {values.map((value) => (
            <Tag key={value}>{value}</Tag>
          ))}
        </Space>
      ),
    },
    {
      title: '状态',
      dataIndex: 'state',
      width: 120,
      render: (value: string) => <StateTag value={value} />,
    },
    {
      title: '创建时间',
      dataIndex: 'createdAt',
      width: 190,
      render: (value: string) => formatTime(value),
    },
    ...(canManage
      ? [
          {
            title: '',
            key: 'actions',
            width: 160,
            render: (_: unknown, key: KeyView) => (
              <Space>
                {key.state === 'ACTIVE' ? (
                  <Button size="small" danger onClick={() => setAction({ kind: 'revoke', key })}>
                    吊销
                  </Button>
                ) : null}
                {key.state === 'ACTIVE' || key.state === 'REVOKED' ? (
                  <Button size="small" danger onClick={() => setAction({ kind: 'destroy', key })}>
                    销毁
                  </Button>
                ) : null}
              </Space>
            ),
          },
        ]
      : []),
  ];

  return (
    <>
      <PageHeader
        eyebrow="KEYS"
        title="密钥管理"
        description="密钥材料永不出现在界面；此处只展示元数据。"
        extra={
          canManage ? (
            <Button type="primary" onClick={() => setCreateOpen(true)}>
              创建密钥
            </Button>
          ) : null
        }
      />
      {keys.isError ? <Alert type="error" showIcon message={errorText(keys.error)} /> : null}
      <Card variant="borderless">
        <Space wrap className="kf-toolbar">
          <Input.Search
            allowClear
            placeholder="搜索名称 / 算法 / ID"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            style={{ width: 280 }}
          />
          <Select
            value={stateFilter}
            onChange={setStateFilter}
            style={{ width: 150 }}
            options={[
              { value: 'ALL', label: '全部状态' },
              { value: 'ACTIVE', label: 'ACTIVE' },
              { value: 'REVOKED', label: 'REVOKED' },
              { value: 'DESTROYED', label: 'DESTROYED' },
            ]}
          />
          <Typography.Text type="secondary">
            共 {items.length} / {keys.data?.total ?? 0} 把
          </Typography.Text>
        </Space>
        <Table
          rowKey="id"
          loading={keys.isLoading}
          columns={columns}
          dataSource={items}
          scroll={{ x: 860 }}
          pagination={{ pageSize: 20, showSizeChanger: false }}
          locale={{ emptyText: '暂无密钥' }}
        />
      </Card>

      <CreateKeyModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={() => {
          void keys.refetch();
        }}
      />

      <ActionModal
        action={action}
        onClose={() => setAction(null)}
        onDone={async (text) => {
          message.success(text);
          setAction(null);
          await queryClient.invalidateQueries({ queryKey: ['keys'] });
        }}
      />
    </>
  );
}

function CreateKeyModal({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: () => void;
}) {
  const { message } = AntApp.useApp();
  const [form] = Form.useForm<{ name: string; type: 'SYMMETRIC' | 'ASYMMETRIC'; purposes: string[] }>();
  const [submitting, setSubmitting] = useState(false);
  const type = Form.useWatch('type', form) ?? 'SYMMETRIC';
  const purposes = type === 'SYMMETRIC' ? ['ENCRYPT', 'DECRYPT'] : ['SIGN', 'VERIFY'];

  async function submit(values: { name: string; type: 'SYMMETRIC' | 'ASYMMETRIC'; purposes: string[] }) {
    setSubmitting(true);
    try {
      await api.createKey({
        name: values.name,
        type: values.type,
        algorithm: values.type === 'SYMMETRIC' ? 'SM4-GCM' : 'SM2',
        purposes: values.purposes,
      });
      message.success('密钥已创建');
      form.resetFields();
      onClose();
      onCreated();
    } catch (error) {
      message.error(errorText(error));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      title="创建密钥"
      open={open}
      onCancel={onClose}
      onOk={() => form.submit()}
      confirmLoading={submitting}
      destroyOnHidden
      okText="创建"
    >
      <Alert
        type="info"
        showIcon
        message="服务端生成密钥材料并由 KEK 包裹；接口只返回元数据。"
        className="kf-form-error"
      />
      <Form
        form={form}
        layout="vertical"
        requiredMark={false}
        initialValues={{ type: 'SYMMETRIC', purposes: ['ENCRYPT', 'DECRYPT'] }}
        onFinish={submit}
        onValuesChange={(changed) => {
          if (changed.type) {
            form.setFieldValue(
              'purposes',
              changed.type === 'SYMMETRIC' ? ['ENCRYPT', 'DECRYPT'] : ['SIGN', 'VERIFY'],
            );
          }
        }}
      >
        <Form.Item
          label="密钥名称"
          name="name"
          rules={[
            { required: true, message: '请输入名称' },
            { max: 64, message: '最多 64 个字符' },
          ]}
        >
          <Input placeholder="例如 archive-dek" />
        </Form.Item>
        <Form.Item label="类型" name="type" rules={[{ required: true }]}>
          <Select
            options={[
              { value: 'SYMMETRIC', label: 'SYMMETRIC · SM4-GCM' },
              { value: 'ASYMMETRIC', label: 'ASYMMETRIC · SM2' },
            ]}
          />
        </Form.Item>
        <Form.Item label="用途" name="purposes" rules={[{ required: true, message: '至少选择一个用途' }]}>
          <Checkbox.Group options={purposes.map((value) => ({ value, label: value }))} />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function ActionModal({
  action,
  onClose,
  onDone,
}: {
  action: { kind: 'revoke' | 'destroy'; key: KeyView } | null;
  onClose: () => void;
  onDone: (text: string) => Promise<void>;
}) {
  const [form] = Form.useForm<{ reason: string; confirmName?: string }>();
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(values: { reason: string; confirmName?: string }) {
    if (!action) return;
    setSubmitting(true);
    setError(null);
    try {
      if (action.kind === 'revoke') {
        await api.revoke(action.key.id, values.reason);
        await onDone('密钥已吊销');
      } else {
        await api.destroy(action.key.id, values.reason, values.confirmName ?? '');
        await onDone('密钥已销毁');
      }
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      title={action?.kind === 'revoke' ? '吊销密钥' : '销毁密钥'}
      open={Boolean(action)}
      onCancel={onClose}
      onOk={() => form.submit()}
      confirmLoading={submitting}
      okButtonProps={{ danger: true }}
      destroyOnHidden
    >
      {action?.kind === 'destroy' ? (
        <Alert type="error" showIcon message="销毁不可逆：密钥材料被删除，历史信封无法再解密。" />
      ) : null}
      {error ? <Alert type="error" showIcon message={error} className="kf-form-error" /> : null}
      <Form form={form} layout="vertical" onFinish={submit} className="kf-form-error">
        <Form.Item
          label="理由"
          name="reason"
          rules={[
            { required: true, message: '请输入理由' },
            { min: 4, message: '至少 4 个字符' },
            { max: 200, message: '最多 200 个字符' },
          ]}
        >
          <Input.TextArea rows={3} />
        </Form.Item>
        {action?.kind === 'destroy' ? (
          <Form.Item
            label="输入密钥名称确认"
            name="confirmName"
            rules={[{ required: true, message: '请输入密钥名称' }]}
          >
            <Input placeholder={action.key.name} />
          </Form.Item>
        ) : null}
      </Form>
    </Modal>
  );
}

type TabKey = 'encrypt' | 'decrypt' | 'sign' | 'verify';

interface OutputState {
  text: string;
  meta?: CryptoMeta | SignMeta;
  valid?: boolean;
}

function CryptoPanel() {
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
        setOutput({ text: base64ToText(result.plaintext), meta: result.meta });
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
        message[result.valid ? 'success' : 'warning'](
          result.valid ? '验签通过' : '验签失败：签名或消息不匹配',
        );
      }
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setRunning(false);
    }
  }

  const labels: Record<TabKey, { input: string; placeholder: string; action: string }> = {
    encrypt: { input: '明文', placeholder: '输入待加密文本，空串也可加密', action: '执行加密' },
    decrypt: { input: '信封 Base64', placeholder: '粘贴信封 Base64', action: '执行解密' },
    sign: { input: '消息', placeholder: '输入待签名消息', action: '执行签名' },
    verify: { input: '消息', placeholder: '输入原始消息', action: '执行验签' },
  };

  return (
    <>
      <PageHeader
        eyebrow="CRYPTO WORKBENCH"
        title="密码运算"
        description="加解密/签名验签由服务端调用 SM4-GCM 与 SM2-SM3；浏览器只接触信封、签名与元数据。"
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
                    label: `${key.name} · ${key.algorithm}`,
                  }))}
                />
                <Typography.Text type="secondary" className="kf-small">
                  {selectedKey
                    ? `用途 ${selectedKey.purposes.join(', ')}`
                    : '没有可用密钥，请联系管理员创建'}
                </Typography.Text>
              </div>
            ) : (
              <Alert type="info" showIcon message="解密从信封头读取 keyId；需要该密钥的 DECRYPT 用途。" />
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
              信封固定 59 B 开销；单请求明文/消息 ≤ 1 MiB；AAD ≤ 4 KiB。验签失败返回 200 + valid=false。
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
        <Typography.Text className="kf-mono kf-small">{shortHash(meta.keyId, 24)}</Typography.Text>
      </Descriptions.Item>
      <Descriptions.Item label="密钥版本">v{meta.keyVersion}</Descriptions.Item>
      <Descriptions.Item label="算法">{meta.alg}</Descriptions.Item>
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
