import { useQuery } from '@tanstack/react-query';
import { Alert, Card, Descriptions, Drawer, Select, Space, Table, Typography } from 'antd';
import { useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { AuditEvent } from '../api/types';
import { PageHeader } from '../components/PageHeader';
import { StateTag } from '../components/StateTag';
import { formatTime, shortHash } from '../lib/format';

const ACTIONS = [
  'KEY_CREATE',
  'KEY_REVOKE',
  'KEY_DESTROY',
  'CRYPTO_ENCRYPT',
  'CRYPTO_DECRYPT',
  'CRYPTO_SIGN',
  'CRYPTO_VERIFY',
  'LOGIN_SUCCESS',
  'PASSWORD_CHANGE',
];

export function AuditPage() {
  const [action, setAction] = useState('ALL');
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<AuditEvent | null>(null);
  const events = useQuery({
    queryKey: ['audit', action, page],
    queryFn: () =>
      api.auditEvents({
        action: action === 'ALL' ? undefined : action,
        page,
        size: 20,
      }),
  });

  const columns = [
    { title: 'seq', dataIndex: 'seq', width: 90 },
    {
      title: '时间',
      dataIndex: 'ts',
      width: 190,
      render: (value: string) => formatTime(value),
    },
    { title: '动作', dataIndex: 'action', width: 180 },
    {
      title: '主体',
      dataIndex: 'actorId',
      width: 220,
      render: (value: string | null, row: AuditEvent) => (
        <Space direction="vertical" size={0}>
          <Typography.Text>{row.actorRole ?? '—'}</Typography.Text>
          <Typography.Text className="kf-mono kf-small">{shortHash(value, 14)}</Typography.Text>
        </Space>
      ),
    },
    {
      title: '资源',
      dataIndex: 'resourceId',
      width: 220,
      render: (value: string | null, row: AuditEvent) => (
        <Space direction="vertical" size={0}>
          <Typography.Text>{row.resourceType ?? '—'}</Typography.Text>
          <Typography.Text className="kf-mono kf-small">{shortHash(value, 14)}</Typography.Text>
        </Space>
      ),
    },
    {
      title: '结果',
      dataIndex: 'outcome',
      width: 120,
      render: (value: string) => <StateTag value={value} />,
    },
    {
      title: 'requestId',
      dataIndex: 'requestId',
      width: 200,
      render: (value: string | null) => (
        <Typography.Text className="kf-mono kf-small">{shortHash(value, 18)}</Typography.Text>
      ),
    },
  ];

  return (
    <>
      <PageHeader
        eyebrow="AUDIT"
        title="审计日志"
        description="只追加记录：登录、密钥生命周期与每次密码运算都写入一条事件。"
      />
      {events.isError ? <Alert type="error" showIcon message={errorText(events.error)} /> : null}
      <Card variant="borderless">
        <Space wrap className="kf-toolbar">
          <Select
            value={action}
            onChange={(value) => {
              setAction(value);
              setPage(0);
            }}
            style={{ width: 220 }}
            options={[{ value: 'ALL', label: '全部动作' }, ...ACTIONS.map((value) => ({ value, label: value }))]}
          />
          <Typography.Text type="secondary">共 {events.data?.total ?? 0} 条</Typography.Text>
        </Space>
        <Table
          rowKey="seq"
          loading={events.isLoading}
          columns={columns}
          dataSource={events.data?.items ?? []}
          scroll={{ x: 1000 }}
          pagination={{
            current: page + 1,
            pageSize: 20,
            total: events.data?.total ?? 0,
            showSizeChanger: false,
            onChange: (nextPage) => setPage(nextPage - 1),
          }}
          onRow={(row) => ({ onClick: () => setSelected(row), className: 'kf-clickable-row' })}
          locale={{ emptyText: '暂无审计事件' }}
        />
      </Card>

      <Drawer
        width={560}
        title={selected ? `事件 #${selected.seq}` : '事件详情'}
        open={Boolean(selected)}
        onClose={() => setSelected(null)}
      >
        {selected ? (
          <Descriptions size="small" column={1} bordered>
            <Descriptions.Item label="时间">{formatTime(selected.ts)}</Descriptions.Item>
            <Descriptions.Item label="动作">{selected.action}</Descriptions.Item>
            <Descriptions.Item label="结果">
              <StateTag value={selected.outcome} />
              {selected.errorCode ? ` ${selected.errorCode}` : ''}
            </Descriptions.Item>
            <Descriptions.Item label="主体">
              {selected.actorRole ?? '—'} · {selected.actorId ?? '—'}
            </Descriptions.Item>
            <Descriptions.Item label="资源">
              {selected.resourceType ?? '—'} · {selected.resourceId ?? '—'}
            </Descriptions.Item>
            <Descriptions.Item label="requestId">{selected.requestId ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="detail">
              <pre className="kf-code">{JSON.stringify(selected.detail, null, 2)}</pre>
            </Descriptions.Item>
          </Descriptions>
        ) : null}
      </Drawer>
    </>
  );
}
