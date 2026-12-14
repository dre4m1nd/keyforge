import { useQuery } from '@tanstack/react-query';
import { Alert, Button, Card, Empty, Input, Select, Space, Table, Tag, Typography } from 'antd';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { KeyView } from '../api/types';
import { useAuth } from '../auth';
import { PageHeader } from '../components/PageHeader';
import { StateTag } from '../components/StateTag';
import { formatTime } from '../lib/format';
import { CreateKeyModal } from './CreateKeyModal';

export function KeysPage() {
  const { user } = useAuth();
  const [createOpen, setCreateOpen] = useState(false);
  const [search, setSearch] = useState('');
  const [stateFilter, setStateFilter] = useState('ALL');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const keys = useQuery({ queryKey: ['keys', 'list'], queryFn: () => api.keys({ size: 200 }) });

  const items = (keys.data?.items ?? []).filter((key) => {
    const matchState = stateFilter === 'ALL' || key.state === stateFilter;
    const matchType = typeFilter === 'ALL' || key.type === typeFilter;
    const term = search.trim().toLowerCase();
    const matchSearch =
      !term ||
      key.name.toLowerCase().includes(term) ||
      key.algorithm.toLowerCase().includes(term) ||
      key.id.toLowerCase().includes(term);
    return matchState && matchType && matchSearch;
  });

  const columns = [
    {
      title: '名称',
      dataIndex: 'name',
      render: (_: string, key: KeyView) => (
        <Space direction="vertical" size={2}>
          <Link to={`/keys/${key.id}`}>{key.name}</Link>
          <Typography.Text type="secondary" className="kf-mono kf-small">
            {key.id}
          </Typography.Text>
        </Space>
      ),
    },
    { title: '类型', dataIndex: 'type', width: 130, render: (value: string) => <Tag>{value}</Tag> },
    { title: '算法', dataIndex: 'algorithm', width: 120 },
    {
      title: '状态',
      dataIndex: 'state',
      width: 120,
      render: (value: string) => <StateTag value={value} />,
    },
    {
      title: '主版本',
      dataIndex: 'activeVersion',
      width: 90,
      render: (value: number) => `v${value}`,
    },
    {
      title: '用途',
      dataIndex: 'purposes',
      render: (values: string[]) => (
        <Space wrap size={4}>
          {values.map((value) => (
            <Tag key={value}>{value}</Tag>
          ))}
        </Space>
      ),
    },
    {
      title: '创建时间',
      dataIndex: 'createdAt',
      width: 180,
      render: (value: string) => formatTime(value),
    },
    {
      title: '',
      key: 'actions',
      width: 90,
      render: (_: unknown, key: KeyView) => <Link to={`/keys/${key.id}`}>详情</Link>,
    },
  ];

  return (
    <>
      <PageHeader
        eyebrow="KEYS"
        title="密钥管理"
        description="密钥材料永不出现在界面；此处只展示元数据、版本与配额。"
        extra={
          user?.role === 'ADMIN' ? (
            <Button type="primary" onClick={() => setCreateOpen(true)}>
              创建密钥
            </Button>
          ) : null
        }
      />

      {keys.isError ? (
        <Alert type="error" showIcon message={errorText(keys.error)} className="kf-form-error" />
      ) : null}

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
          <Select
            value={typeFilter}
            onChange={setTypeFilter}
            style={{ width: 170 }}
            options={[
              { value: 'ALL', label: '全部类型' },
              { value: 'SYMMETRIC', label: 'SYMMETRIC' },
              { value: 'ASYMMETRIC', label: 'ASYMMETRIC' },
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
          scroll={{ x: 980 }}
          pagination={{ pageSize: 20, showSizeChanger: false }}
          locale={{
            emptyText: (
              <Empty
                description={
                  user?.role === 'USER' ? '没有 ACL 授权的密钥' : '暂无密钥，创建第一把 SM4 或 SM2 密钥'
                }
              />
            ),
          }}
        />
      </Card>

      <CreateKeyModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={() => {
          void keys.refetch();
        }}
      />
    </>
  );
}
