import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert,
  App as AntApp,
  Button,
  Card,
  Form,
  Input,
  Modal,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { User } from '../api/types';
import { PageHeader } from '../components/PageHeader';
import { RoleTag, StateTag } from '../components/StateTag';
import { formatTime } from '../lib/format';

export function UsersPage() {
  const { message } = AntApp.useApp();
  const queryClient = useQueryClient();
  const [createOpen, setCreateOpen] = useState(false);
  const [editing, setEditing] = useState<User | null>(null);
  const [resetting, setResetting] = useState<User | null>(null);
  const [createForm] = Form.useForm<{
    username: string;
    role: 'USER' | 'AUDITOR';
    initialPassword: string;
  }>();
  const [editForm] = Form.useForm<{ role: string; state: string }>();
  const [resetForm] = Form.useForm<{ newPassword: string }>();

  const users = useQuery({ queryKey: ['users', 'list'], queryFn: () => api.users({ size: 200 }) });

  async function refresh() {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['users'] }),
      queryClient.invalidateQueries({ queryKey: ['system'] }),
    ]);
  }

  async function create(values: { username: string; role: 'USER' | 'AUDITOR'; initialPassword: string }) {
    try {
      await api.createUser(values);
      message.success('用户已创建，首次登录会强制改密');
      setCreateOpen(false);
      createForm.resetFields();
      await refresh();
    } catch (error) {
      message.error(errorText(error));
    }
  }

  async function saveEdit(values: { role: string; state: string }) {
    if (!editing) return;
    try {
      await api.patchUser(editing.id, values);
      message.success('用户已更新，旧会话已踢出');
      setEditing(null);
      await refresh();
    } catch (error) {
      message.error(errorText(error));
    }
  }

  async function resetPassword(values: { newPassword: string }) {
    if (!resetting) return;
    try {
      await api.resetPassword(resetting.id, values.newPassword);
      message.success('口令已重置，该用户下次登录必须改密');
      setResetting(null);
      resetForm.resetFields();
      await refresh();
    } catch (error) {
      message.error(errorText(error));
    }
  }

  const columns = [
    { title: '用户名', dataIndex: 'username' },
    {
      title: '角色',
      dataIndex: 'role',
      width: 120,
      render: (value: string) => <RoleTag role={value} />,
    },
    {
      title: '状态',
      dataIndex: 'state',
      width: 120,
      render: (value: string) => <StateTag value={value} />,
    },
    {
      title: '强制改密',
      dataIndex: 'mustChangePassword',
      width: 120,
      render: (value: boolean) => (
        <Tag color={value ? 'warning' : 'default'}>{value ? 'REQUIRED' : 'NO'}</Tag>
      ),
    },
    {
      title: '创建时间',
      dataIndex: 'createdAt',
      width: 190,
      render: (value: string) => formatTime(value),
    },
    {
      title: 'ID',
      dataIndex: 'id',
      render: (value: string) => <Typography.Text className="kf-mono kf-small">{value}</Typography.Text>,
    },
    {
      title: '',
      key: 'actions',
      width: 200,
      render: (_: unknown, row: User) => (
        <Space>
          <Button size="small" onClick={() => setEditing(row)}>
            角色/状态
          </Button>
          <Button size="small" onClick={() => setResetting(row)}>
            重置口令
          </Button>
        </Space>
      ),
    },
  ];

  return (
    <>
      <PageHeader
        eyebrow="USERS"
        title="用户管理"
        description="改角色/锁定会踢出该用户全部 Sa-Token 会话；创建与重置口令均强制下次改密。"
        extra={
          <Button type="primary" onClick={() => setCreateOpen(true)}>
            创建用户
          </Button>
        }
      />

      {users.isError ? <Alert type="error" showIcon message={errorText(users.error)} /> : null}

      <Card variant="borderless">
        <Table
          rowKey="id"
          loading={users.isLoading}
          columns={columns}
          dataSource={users.data?.items ?? []}
          scroll={{ x: 1000 }}
          pagination={{ pageSize: 20, showSizeChanger: false }}
          locale={{ emptyText: '暂无用户' }}
        />
      </Card>

      <Modal
        title="创建用户"
        open={createOpen}
        onCancel={() => setCreateOpen(false)}
        onOk={() => createForm.submit()}
        destroyOnHidden
      >
        <Alert
          type="info"
          showIcon
          message="只能创建 USER / AUDITOR；初始口令至少 10 位、三类字符。"
          className="kf-form-error"
        />
        <Form form={createForm} layout="vertical" onFinish={create} initialValues={{ role: 'USER' }}>
          <Form.Item
            label="用户名"
            name="username"
            rules={[
              { required: true, message: '请输入用户名' },
              { min: 3, max: 64, message: '3–64 个字符' },
            ]}
          >
            <Input autoComplete="off" />
          </Form.Item>
          <Form.Item label="角色" name="role" rules={[{ required: true }]}>
            <Select
              options={[
                { value: 'USER', label: 'USER' },
                { value: 'AUDITOR', label: 'AUDITOR' },
              ]}
            />
          </Form.Item>
          <Form.Item
            label="初始口令"
            name="initialPassword"
            rules={[
              { required: true, message: '请输入初始口令' },
              { min: 10, message: '至少 10 个字符' },
            ]}
          >
            <Input.Password autoComplete="new-password" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={`更新 ${editing?.username ?? ''}`}
        open={Boolean(editing)}
        onCancel={() => setEditing(null)}
        onOk={() => editForm.submit()}
        destroyOnHidden
      >
        <Form
          form={editForm}
          layout="vertical"
          onFinish={saveEdit}
          initialValues={{ role: editing?.role, state: editing?.state }}
          key={editing?.id}
        >
          <Form.Item label="角色" name="role" rules={[{ required: true }]}>
            <Select
              options={[
                { value: 'ADMIN', label: 'ADMIN' },
                { value: 'USER', label: 'USER' },
                { value: 'AUDITOR', label: 'AUDITOR' },
              ]}
            />
          </Form.Item>
          <Form.Item label="状态" name="state" rules={[{ required: true }]}>
            <Select
              options={[
                { value: 'ACTIVE', label: 'ACTIVE' },
                { value: 'LOCKED', label: 'LOCKED' },
                { value: 'DISABLED', label: 'DISABLED' },
              ]}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={`重置 ${resetting?.username ?? ''} 的口令`}
        open={Boolean(resetting)}
        onCancel={() => setResetting(null)}
        onOk={() => resetForm.submit()}
        destroyOnHidden
      >
        <Form form={resetForm} layout="vertical" onFinish={resetPassword}>
          <Form.Item
            label="新口令"
            name="newPassword"
            rules={[
              { required: true, message: '请输入新口令' },
              { min: 10, message: '至少 10 个字符' },
            ]}
          >
            <Input.Password autoComplete="new-password" />
          </Form.Item>
        </Form>
      </Modal>
    </>
  );
}
