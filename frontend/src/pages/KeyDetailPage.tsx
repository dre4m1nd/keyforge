import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert,
  App as AntApp,
  Button,
  Card,
  Checkbox,
  Descriptions,
  Divider,
  Form,
  Input,
  Modal,
  Progress,
  Result,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { AclView, KeyVersion } from '../api/types';
import { useAuth } from '../auth';
import { PageHeader } from '../components/PageHeader';
import { StateTag } from '../components/StateTag';
import { formatTime, shortHash } from '../lib/format';

type ActionKind = 'rotate' | 'revoke' | 'destroy' | 'activate';

interface ActionState {
  kind: ActionKind;
  version?: number;
}

export function KeyDetailPage() {
  const { id } = useParams<{ id: string }>();
  const keyId = id ?? '';
  const navigate = useNavigate();
  const { user } = useAuth();
  const { message } = AntApp.useApp();
  const queryClient = useQueryClient();
  const [action, setAction] = useState<ActionState | null>(null);
  const [aclOpen, setAclOpen] = useState(false);
  const [actionForm] = Form.useForm<{ reason: string; confirmName: string }>();
  const [aclForm] = Form.useForm<{
    principalId: string;
    permissions: string[];
    revokePrincipalId?: string;
  }>();

  const keyQuery = useQuery({
    queryKey: ['key', keyId],
    queryFn: () => api.key(keyId),
    enabled: Boolean(keyId),
  });
  const versions = useQuery({
    queryKey: ['key', keyId, 'versions'],
    queryFn: () => api.versions(keyId),
    enabled: Boolean(keyId),
  });
  const usage = useQuery({
    queryKey: ['key', keyId, 'usage'],
    queryFn: () => api.usage(keyId),
    enabled: Boolean(keyId),
  });
  const users = useQuery({
    queryKey: ['users', 'acl-options'],
    queryFn: () => api.users({ size: 200 }),
    enabled: user?.role === 'ADMIN',
  });

  const key = keyQuery.data;
  const isAdmin = user?.role === 'ADMIN';
  const permissions = key?.type === 'SYMMETRIC' ? ['ENCRYPT', 'DECRYPT'] : ['SIGN', 'VERIFY'];
  const principalOptions = (users.data?.items ?? [])
    .filter((candidate) => candidate.role === 'USER')
    .map((candidate) => ({ value: candidate.id, label: `${candidate.username} · ${candidate.state}` }));

  if (keyQuery.isError) {
    return <Result status="404" title="密钥不存在或不可见" subTitle={errorText(keyQuery.error)} />;
  }

  async function refresh() {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['key', keyId] }),
      queryClient.invalidateQueries({ queryKey: ['keys'] }),
    ]);
  }

  async function submitAction(values: { reason: string; confirmName?: string }) {
    if (!key || !action) return;
    try {
      if (action.kind === 'rotate') {
        await api.rotate(key.id, values.reason);
      } else if (action.kind === 'revoke') {
        await api.revoke(key.id, values.reason);
      } else if (action.kind === 'destroy') {
        await api.destroy(key.id, values.reason, values.confirmName ?? '');
      } else if (action.kind === 'activate' && action.version) {
        await api.activate(key.id, action.version, values.reason);
      }
      message.success('操作已完成');
      setAction(null);
      actionForm.resetFields();
      await refresh();
    } catch (error) {
      message.error(errorText(error));
    }
  }

  async function submitAcl(values: {
    principalId: string;
    permissions: string[];
    revokePrincipalId?: string;
  }) {
    if (!key) return;
    try {
      await api.updateAcl(key.id, {
        grants: values.permissions?.length
          ? [
              {
                principalType: 'USER',
                principalId: values.principalId,
                permissions: values.permissions,
              },
            ]
          : [],
        revokes: values.revokePrincipalId
          ? [{ principalType: 'USER', principalId: values.revokePrincipalId }]
          : [],
      });
      message.success('ACL 已更新');
      setAclOpen(false);
      aclForm.resetFields();
      await refresh();
    } catch (error) {
      message.error(errorText(error));
    }
  }

  const usagePercent = usage.data
    ? usage.data.totalLimit
      ? Math.min(100, (usage.data.usedTotal / usage.data.totalLimit) * 100)
      : usage.data.windowLimit
        ? Math.min(100, (usage.data.usedWindow / usage.data.windowLimit) * 100)
        : 0
    : 0;

  const versionColumns = [
    {
      title: '版本',
      dataIndex: 'version',
      width: 90,
      render: (value: number) => `v${value}`,
    },
    {
      title: '状态',
      dataIndex: 'state',
      width: 130,
      render: (value: string) => <StateTag value={value} />,
    },
    {
      title: '创建时间',
      dataIndex: 'createdAt',
      render: (value: string) => formatTime(value),
    },
    {
      title: '激活时间',
      dataIndex: 'activatedAt',
      render: (value: string | null) => formatTime(value),
    },
    {
      title: '公钥摘要',
      dataIndex: 'publicDigest',
      render: (value: string | null) => (
        <Typography.Text className="kf-mono kf-small">{shortHash(value, 16)}</Typography.Text>
      ),
    },
    {
      title: '',
      key: 'actions',
      width: 90,
      render: (_: unknown, row: KeyVersion) =>
        isAdmin && row.state === 'DEPRECATED' ? (
          <Button
            size="small"
            onClick={() => {
              setAction({ kind: 'activate', version: row.version });
              actionForm.resetFields();
            }}
          >
            激活
          </Button>
        ) : null,
    },
  ];

  const aclColumns = [
    { title: '主体', dataIndex: 'principalType', width: 120 },
    {
      title: '主体 ID',
      dataIndex: 'principalId',
      render: (value: string) => <Typography.Text className="kf-mono kf-small">{value}</Typography.Text>,
    },
    {
      title: '权限',
      dataIndex: 'permissions',
      render: (values: string[]) => (
        <Space wrap size={4}>
          {values.map((value) => (
            <Tag key={value}>{value}</Tag>
          ))}
        </Space>
      ),
    },
  ];

  return (
    <>
      <PageHeader
        eyebrow="KEY DETAIL"
        title={key?.name ?? '密钥详情'}
        description={
          key ? `${key.id} · 创建于 ${formatTime(key.createdAt)} · 主版本 v${key.activeVersion}` : undefined
        }
        extra={
          <Space wrap>
            {isAdmin && key?.state === 'ACTIVE' ? (
              <Button
                onClick={() => {
                  setAction({ kind: 'rotate' });
                  actionForm.resetFields();
                }}
              >
                轮换
              </Button>
            ) : null}
            {isAdmin && key?.state === 'ACTIVE' ? (
              <Button
                danger
                onClick={() => {
                  setAction({ kind: 'revoke' });
                  actionForm.resetFields();
                }}
              >
                吊销
              </Button>
            ) : null}
            {isAdmin && (key?.state === 'ACTIVE' || key?.state === 'REVOKED') ? (
              <Button
                danger
                onClick={() => {
                  setAction({ kind: 'destroy' });
                  actionForm.resetFields();
                }}
              >
                销毁
              </Button>
            ) : null}
            {isAdmin ? <Button onClick={() => setAclOpen(true)}>ACL</Button> : null}
            <Button onClick={() => navigate('/keys')}>返回列表</Button>
          </Space>
        }
      />

      {key ? <StateTag value={key.state} /> : null}

      <Card variant="borderless" loading={keyQuery.isLoading} className="kf-detail-card">
        <Descriptions size="small" column={{ xs: 1, sm: 2, xl: 3 }}>
          <Descriptions.Item label="类型 / 算法">
            {key?.type} · {key?.algorithm}
          </Descriptions.Item>
          <Descriptions.Item label="用途">
            <Space wrap size={4}>
              {(key?.purposes ?? []).map((purpose) => (
                <Tag key={purpose}>{purpose}</Tag>
              ))}
            </Space>
          </Descriptions.Item>
          <Descriptions.Item label="主版本">v{key?.activeVersion}</Descriptions.Item>
          <Descriptions.Item label="Owner">{shortHash(key?.ownerId, 18)}</Descriptions.Item>
          <Descriptions.Item label="总量配额">
            {usage.data
              ? `${usage.data.usedTotal.toLocaleString()} / ${usage.data.totalLimit?.toLocaleString() ?? '不限制'}`
              : '—'}
          </Descriptions.Item>
          <Descriptions.Item label="窗口配额">
            {usage.data
              ? `${usage.data.usedWindow.toLocaleString()} / ${usage.data.windowLimit?.toLocaleString() ?? '不限制'} · ${usage.data.windowSeconds ?? '—'} s`
              : '—'}
          </Descriptions.Item>
        </Descriptions>
      </Card>

      <div className="kf-grid-2">
        <Card title="版本" variant="borderless">
          <Table
            rowKey="version"
            size="small"
            loading={versions.isLoading}
            columns={versionColumns}
            dataSource={versions.data ?? []}
            pagination={false}
            locale={{ emptyText: '暂无版本' }}
          />
        </Card>
        <Card title="配额" variant="borderless">
          {usage.data ? (
            <Space direction="vertical" size={12} style={{ width: '100%' }}>
              <Progress
                percent={Math.round(usagePercent)}
                status={usagePercent >= 80 ? 'exception' : 'normal'}
              />
              <Typography.Text type="secondary">
                窗口起点 {formatTime(usage.data.windowStart)}；配额耗尽返回 403 KF-2004；限流返回 429 +
                Retry-After。
              </Typography.Text>
            </Space>
          ) : (
            <Typography.Text type="secondary">用量不可见或暂无配额。</Typography.Text>
          )}
          {isAdmin ? (
            <>
              <Divider />
              <Space wrap>
                <Tag>{key?.state}</Tag>
                <Typography.Text type="secondary">
                  吊销后所有版本 RETIRED；销毁会清除包裹材料且不可逆。
                </Typography.Text>
              </Space>
            </>
          ) : null}
        </Card>
      </div>

      {isAdmin ? (
        <Card title="ACL" variant="borderless" className="kf-quick-card">
          <Table
            rowKey={(row: AclView) => `${row.principalType}:${row.principalId}`}
            size="small"
            columns={aclColumns}
            dataSource={key?.acl ?? []}
            pagination={false}
            locale={{ emptyText: '未配置 ACL；USER 看不到该密钥' }}
          />
        </Card>
      ) : null}

      <Modal
        title={
          action?.kind === 'rotate'
            ? '轮换密钥'
            : action?.kind === 'revoke'
              ? '吊销密钥'
              : action?.kind === 'destroy'
                ? '销毁密钥'
                : `激活版本 v${action?.version ?? ''}`
        }
        open={Boolean(action)}
        onCancel={() => setAction(null)}
        onOk={() => actionForm.submit()}
        okText="确认"
        okButtonProps={{ danger: action?.kind === 'revoke' || action?.kind === 'destroy' }}
        destroyOnHidden
      >
        {action?.kind === 'destroy' ? (
          <Alert
            type="error"
            showIcon
            message="销毁不可逆：包裹材料将被清空，历史信封无法再解密。"
            className="kf-form-error"
          />
        ) : null}
        {action?.kind === 'activate' ? (
          <Alert
            type="warning"
            showIcon
            message="激活旧版本会切换主版本指针；旧版本将重新用于加密/签名。"
            className="kf-form-error"
          />
        ) : null}
        <Form form={actionForm} layout="vertical" onFinish={submitAction}>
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
              <Input placeholder={key?.name} />
            </Form.Item>
          ) : null}
        </Form>
      </Modal>

      <Modal
        title="更新 ACL"
        open={aclOpen}
        onCancel={() => setAclOpen(false)}
        onOk={() => aclForm.submit()}
        destroyOnHidden
      >
        <Alert
          type="info"
          showIcon
          message="未授权资源统一返回 404；撤销权限后立即失效。"
          className="kf-form-error"
        />
        <Form form={aclForm} layout="vertical" onFinish={submitAcl}>
          <Form.Item label="授予主体" name="principalId" rules={[{ required: true, message: '选择 USER' }]}>
            <Select showSearch optionFilterProp="label" options={principalOptions} />
          </Form.Item>
          <Form.Item label="授予权限" name="permissions" rules={[{ required: true, message: '选择权限' }]}>
            <Checkbox.Group options={permissions.map((value) => ({ value, label: value }))} />
          </Form.Item>
          <Form.Item label="撤销主体（可选）" name="revokePrincipalId">
            <Select allowClear showSearch optionFilterProp="label" options={principalOptions} />
          </Form.Item>
        </Form>
      </Modal>
    </>
  );
}
