import { useQuery } from '@tanstack/react-query';
import {
  Alert,
  Button,
  Card,
  Descriptions,
  Drawer,
  Form,
  Input,
  InputNumber,
  Modal,
  Select,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useMemo, useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { AuditEvent, VerifyResult } from '../api/types';
import { PageHeader } from '../components/PageHeader';
import { StateTag } from '../components/StateTag';
import { formatTime, shortHash } from '../lib/format';

export function AuditPage() {
  const [action, setAction] = useState('ALL');
  const [outcome, setOutcome] = useState('ALL');
  const [resourceId, setResourceId] = useState('');
  const [actorId, setActorId] = useState('');
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<AuditEvent | null>(null);
  const [verifyOpen, setVerifyOpen] = useState(false);
  const [verifyResult, setVerifyResult] = useState<VerifyResult | null>(null);
  const [verifyError, setVerifyError] = useState<string | null>(null);
  const [verifying, setVerifying] = useState(false);
  const [verifyForm] = Form.useForm<{ fromSeq: number; toSeq: number }>();

  const events = useQuery({
    queryKey: ['audit', 'events', action, outcome, resourceId, actorId, page],
    queryFn: () =>
      api.auditEvents({
        action: action === 'ALL' ? undefined : action,
        outcome: outcome === 'ALL' ? undefined : outcome,
        resourceId: resourceId.trim() || undefined,
        actorId: actorId.trim() || undefined,
        page,
        size: 20,
      }),
  });

  const checkpoint = useQuery({ queryKey: ['checkpoint'], queryFn: () => api.checkpoint() });

  const maxSeq = useMemo(() => {
    const first = events.data?.items[0];
    return first?.seq ?? checkpoint.data?.lastVerifiedSeq ?? 1;
  }, [events.data, checkpoint.data]);

  async function verify(values: { fromSeq: number; toSeq: number }) {
    setVerifying(true);
    setVerifyError(null);
    try {
      const result = await api.auditVerify(values.fromSeq, values.toSeq);
      setVerifyResult(result);
      setVerifyOpen(false);
      await Promise.all([events.refetch(), checkpoint.refetch()]);
    } catch (error) {
      setVerifyError(errorText(error));
    } finally {
      setVerifying(false);
    }
  }

  const columns = [
    {
      title: 'Seq',
      dataIndex: 'seq',
      width: 90,
      render: (value: number) => `#${value}`,
    },
    {
      title: '时间',
      dataIndex: 'ts',
      width: 170,
      render: (value: string) => formatTime(value),
    },
    { title: '阶段', dataIndex: 'phase', width: 100, render: (value: string) => <Tag>{value}</Tag> },
    { title: '动作', dataIndex: 'action', width: 170 },
    {
      title: '主体',
      dataIndex: 'actorId',
      width: 180,
      render: (_: string, row: AuditEvent) => (
        <Space direction="vertical" size={0}>
          <Tag>{row.actorRole ?? '—'}</Tag>
          <Typography.Text className="kf-mono kf-small">{shortHash(row.actorId, 14)}</Typography.Text>
        </Space>
      ),
    },
    {
      title: '资源',
      dataIndex: 'resourceId',
      width: 170,
      render: (value: string, row: AuditEvent) => (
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
      title: 'entryHash',
      dataIndex: 'entryHash',
      width: 140,
      render: (value: string) => (
        <Typography.Text className="kf-mono kf-small">{shortHash(value, 14)}</Typography.Text>
      ),
    },
  ];

  return (
    <>
      <PageHeader
        eyebrow="AUDIT"
        title="审计日志"
        description="只追加、SM3 链 + HMAC-SM3；校验会推进检查点并追加 AUDIT_VERIFY。"
        extra={
          <Button
            type="primary"
            onClick={() => {
              verifyForm.setFieldsValue({ fromSeq: 1, toSeq: maxSeq });
              setVerifyOpen(true);
            }}
          >
            校验审计链
          </Button>
        }
      />

      {verifyResult ? (
        <Alert
          type={verifyResult.valid ? 'success' : 'error'}
          showIcon
          closable
          onClose={() => setVerifyResult(null)}
          message={verifyResult.valid ? '审计链校验通过' : '审计链校验失败'}
          description={
            <span>
              范围 #{verifyResult.fromSeq}–#{verifyResult.toSeq}，检查 {verifyResult.entriesChecked} 条，耗时{' '}
              {verifyResult.durationMs} ms，检查点 #{verifyResult.lastVerifiedSeq}
              {verifyResult.firstInvalidSeq ? `，首个无效记录 #${verifyResult.firstInvalidSeq}` : ''}
            </span>
          }
          className="kf-form-error"
        />
      ) : null}
      {verifyError ? <Alert type="error" showIcon message={verifyError} className="kf-form-error" /> : null}

      {events.isError ? <Alert type="error" showIcon message={errorText(events.error)} /> : null}

      <Card
        variant="borderless"
        title="检查点"
        extra={<Tag color="blue">#{checkpoint.data?.lastVerifiedSeq ?? 0}</Tag>}
        className="kf-form-error"
      >
        <Space direction="vertical" size={4}>
          <Typography.Text>
            链尾哈希{' '}
            <Typography.Text className="kf-mono">
              {shortHash(checkpoint.data?.lastVerifiedHash, 24)}
            </Typography.Text>
          </Typography.Text>
          <Typography.Text type="secondary">
            上次校验 {formatTime(checkpoint.data?.updatedAt)}
          </Typography.Text>
        </Space>
      </Card>

      <Card variant="borderless">
        <Space wrap className="kf-toolbar">
          <Select
            value={action}
            onChange={(value) => {
              setAction(value);
              setPage(0);
            }}
            style={{ width: 200 }}
            options={[
              { value: 'ALL', label: '全部动作' },
              { value: 'KEY_CREATE', label: 'KEY_CREATE' },
              { value: 'KEY_ROTATE', label: 'KEY_ROTATE' },
              { value: 'KEY_ACTIVATE', label: 'KEY_ACTIVATE' },
              { value: 'KEY_REVOKE', label: 'KEY_REVOKE' },
              { value: 'KEY_DESTROY', label: 'KEY_DESTROY' },
              { value: 'CRYPTO_ENCRYPT', label: 'CRYPTO_ENCRYPT' },
              { value: 'CRYPTO_DECRYPT', label: 'CRYPTO_DECRYPT' },
              { value: 'CRYPTO_SIGN', label: 'CRYPTO_SIGN' },
              { value: 'CRYPTO_VERIFY', label: 'CRYPTO_VERIFY' },
              { value: 'AUDIT_VERIFY', label: 'AUDIT_VERIFY' },
            ]}
          />
          <Select
            value={outcome}
            onChange={(value) => {
              setOutcome(value);
              setPage(0);
            }}
            style={{ width: 150 }}
            options={[
              { value: 'ALL', label: '全部结果' },
              { value: 'SUCCESS', label: 'SUCCESS' },
              { value: 'FAILED', label: 'FAILED' },
              { value: 'DENIED', label: 'DENIED' },
              { value: 'PENDING', label: 'PENDING' },
            ]}
          />
          <Input
            allowClear
            placeholder="资源 ID"
            value={resourceId}
            onChange={(event) => {
              setResourceId(event.target.value);
              setPage(0);
            }}
            style={{ width: 220 }}
          />
          <Input
            allowClear
            placeholder="主体 ID"
            value={actorId}
            onChange={(event) => {
              setActorId(event.target.value);
              setPage(0);
            }}
            style={{ width: 220 }}
          />
          <Typography.Text type="secondary">共 {events.data?.total ?? 0} 条</Typography.Text>
        </Space>
        <Table
          rowKey="seq"
          loading={events.isLoading}
          columns={columns}
          dataSource={events.data?.items ?? []}
          scroll={{ x: 1100 }}
          pagination={{
            current: (events.data?.page ?? 0) + 1,
            pageSize: events.data?.size ?? 20,
            total: events.data?.total ?? 0,
            showSizeChanger: false,
            onChange: (nextPage) => setPage(nextPage - 1),
          }}
          onRow={(row) => ({ onClick: () => setSelected(row), className: 'kf-clickable-row' })}
          locale={{ emptyText: '暂无审计事件' }}
        />
      </Card>

      <Modal
        title="校验审计链"
        open={verifyOpen}
        onCancel={() => setVerifyOpen(false)}
        onOk={() => verifyForm.submit()}
        confirmLoading={verifying}
        destroyOnHidden
      >
        <Alert
          type="info"
          showIcon
          message="校验范围在开始前固定；成功后推进检查点并追加 AUDIT_VERIFY。"
          className="kf-form-error"
        />
        <Form form={verifyForm} layout="vertical" onFinish={verify}>
          <Space size={12} style={{ display: 'flex' }}>
            <Form.Item label="fromSeq" name="fromSeq" rules={[{ required: true }]} style={{ flex: 1 }}>
              <InputNumber min={1} style={{ width: '100%' }} />
            </Form.Item>
            <Form.Item label="toSeq" name="toSeq" rules={[{ required: true }]} style={{ flex: 1 }}>
              <InputNumber min={1} style={{ width: '100%' }} />
            </Form.Item>
          </Space>
        </Form>
      </Modal>

      <Drawer
        width={620}
        title={selected ? `事件 #${selected.seq}` : '事件详情'}
        open={Boolean(selected)}
        onClose={() => setSelected(null)}
      >
        {selected ? (
          <Descriptions size="small" column={1} bordered>
            <Descriptions.Item label="时间">{formatTime(selected.ts)}</Descriptions.Item>
            <Descriptions.Item label="阶段 / 动作">
              {selected.phase} · {selected.action}
            </Descriptions.Item>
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
            <Descriptions.Item label="prevHash">
              <Typography.Text className="kf-mono kf-small">{selected.prevHash}</Typography.Text>
            </Descriptions.Item>
            <Descriptions.Item label="entryHash">
              <Typography.Text className="kf-mono kf-small">{selected.entryHash}</Typography.Text>
            </Descriptions.Item>
            <Descriptions.Item label="MAC">
              <Typography.Text className="kf-mono kf-small">{selected.mac}</Typography.Text>
            </Descriptions.Item>
            <Descriptions.Item label="detail">
              <pre className="kf-code">{JSON.stringify(selected.detail, null, 2)}</pre>
            </Descriptions.Item>
          </Descriptions>
        ) : null}
      </Drawer>
    </>
  );
}
