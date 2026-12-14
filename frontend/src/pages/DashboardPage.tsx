import { useQuery } from '@tanstack/react-query';
import { Alert, Button, Card, Col, Row, Space, Statistic, Table, Tag, Typography } from 'antd';
import { useNavigate } from 'react-router-dom';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { AuditEvent } from '../api/types';
import { useAuth } from '../auth';
import { PageHeader } from '../components/PageHeader';
import { StateTag } from '../components/StateTag';
import { formatTime, shortHash } from '../lib/format';

export function DashboardPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const role = user?.role ?? 'USER';

  const keys = useQuery({ queryKey: ['keys', 'dashboard'], queryFn: () => api.keys({ size: 200 }) });
  const system = useQuery({
    queryKey: ['system'],
    queryFn: () => api.system(),
    enabled: role === 'ADMIN',
  });
  const recentAudit = useQuery({
    queryKey: ['audit', 'recent'],
    queryFn: () => api.auditEvents({ size: 5, page: 0 }),
    enabled: role === 'AUDITOR',
  });
  const checkpoint = useQuery({
    queryKey: ['checkpoint'],
    queryFn: () => api.checkpoint(),
    enabled: role === 'AUDITOR',
  });
  const health = useQuery({ queryKey: ['health'], queryFn: () => api.health(), refetchInterval: 30_000 });

  const items = keys.data?.items ?? [];
  const active = items.filter((key) => key.state === 'ACTIVE').length;
  const revoked = items.filter((key) => key.state === 'REVOKED').length;
  const checkpointInfo =
    role === 'AUDITOR' ? checkpoint.data : role === 'ADMIN' ? system.data?.audit : undefined;
  const checkpointValue =
    role === 'AUDITOR'
      ? (checkpoint.data?.lastVerifiedSeq ?? 0)
      : role === 'ADMIN'
        ? (system.data?.audit?.lastVerifiedSeq ?? 0)
        : 0;

  const auditColumns = [
    {
      title: 'Seq',
      dataIndex: 'seq',
      width: 90,
      render: (value: number) => `#${value}`,
    },
    { title: '动作', dataIndex: 'action' },
    {
      title: '主体',
      dataIndex: 'actorRole',
      render: (_: string, row: AuditEvent) => `${row.actorRole ?? '—'} · ${shortHash(row.actorId, 8)}`,
    },
    {
      title: '结果',
      dataIndex: 'outcome',
      width: 110,
      render: (value: string) => <StateTag value={value} />,
    },
  ];

  return (
    <>
      <PageHeader
        eyebrow="DASHBOARD"
        title="系统概览"
        description="密钥、审计链与依赖状态的只读视图；所有数字来自当前会话可见范围。"
        extra={
          <Space wrap>
            <Button onClick={() => navigate('/keys')}>查看密钥</Button>
            {role === 'USER' ? (
              <Button type="primary" onClick={() => navigate('/crypto')}>
                进入运算台
              </Button>
            ) : null}
            {role === 'AUDITOR' ? (
              <Button type="primary" onClick={() => navigate('/audit')}>
                校验审计链
              </Button>
            ) : null}
            {role === 'ADMIN' ? (
              <Button type="primary" onClick={() => navigate('/admin/users')}>
                用户管理
              </Button>
            ) : null}
          </Space>
        }
      />

      {keys.isError ? <Alert type="error" showIcon message={errorText(keys.error)} /> : null}

      <Row gutter={[12, 12]} className="kf-stat-grid">
        {[
          { label: '密钥总数', value: keys.data?.total ?? 0, hint: '当前角色可见' },
          { label: '活跃密钥', value: active, hint: 'ACTIVE 状态' },
          {
            label: '审计检查点',
            value: checkpointValue,
            hint: role === 'USER' ? '仅审计员可校验' : '最近校验序号',
          },
          {
            label: '已吊销',
            value: revoked,
            hint: 'REVOKED / 待销毁',
            warn: revoked > 0,
          },
        ].map((stat) => (
          <Col xs={24} sm={12} lg={6} key={stat.label}>
            <Card className="kf-stat" variant="borderless">
              <Statistic
                title={stat.label}
                value={stat.value}
                valueStyle={stat.warn ? { color: '#b45309' } : undefined}
              />
              <Typography.Text type="secondary">{stat.hint}</Typography.Text>
            </Card>
          </Col>
        ))}
      </Row>

      <Row gutter={[14, 14]}>
        <Col xs={24} xl={14}>
          <Card
            title={role === 'AUDITOR' ? '最近审计事件' : role === 'ADMIN' ? '系统计数' : '可见密钥'}
            variant="borderless"
            extra={
              role === 'AUDITOR' ? (
                <Button size="small" onClick={() => navigate('/audit')}>
                  查看审计
                </Button>
              ) : null
            }
          >
            {role === 'AUDITOR' ? (
              <Table
                size="small"
                rowKey="seq"
                loading={recentAudit.isLoading}
                columns={auditColumns}
                dataSource={recentAudit.data?.items ?? []}
                pagination={false}
                locale={{ emptyText: '暂无审计事件' }}
              />
            ) : role === 'ADMIN' ? (
              <Space direction="vertical" size={12} style={{ width: '100%' }}>
                <Typography.Text>
                  用户总数 <Typography.Text strong>{system.data?.users.total ?? '—'}</Typography.Text>
                  ，管理员 {system.data?.users.admins ?? '—'}，使用者 {system.data?.users.operators ?? '—'}
                  ，审计员 {system.data?.users.auditors ?? '—'}
                </Typography.Text>
                <Typography.Text>
                  密钥总数 <Typography.Text strong>{system.data?.keys.total ?? '—'}</Typography.Text>
                </Typography.Text>
                <Button size="small" onClick={() => navigate('/keys')}>
                  前往密钥管理
                </Button>
              </Space>
            ) : (
              <Space direction="vertical" size={12} style={{ width: '100%' }}>
                <Typography.Text>
                  当前可见 {items.length} 把密钥，其中 ACTIVE {active} 把。
                </Typography.Text>
                <Space wrap>
                  <Tag color="blue">SM4-GCM</Tag>
                  <Tag color="purple">SM2</Tag>
                  <Button size="small" type="primary" onClick={() => navigate('/crypto')}>
                    打开运算台
                  </Button>
                </Space>
              </Space>
            )}
          </Card>
        </Col>

        <Col xs={24} xl={10}>
          <Card
            title="依赖与审计链"
            variant="borderless"
            extra={
              <Tag color={health.data?.status === 'UP' ? 'success' : 'error'}>
                {health.data?.status ?? 'UNKNOWN'}
              </Tag>
            }
          >
            <Space direction="vertical" size={12} style={{ width: '100%' }}>
              <div className="kf-kv">
                <span>检查点</span>
                <strong>#{checkpointValue}</strong>
              </div>
              <div className="kf-kv">
                <span>链尾哈希</span>
                <code>{shortHash(checkpointInfo?.lastVerifiedHash)}</code>
              </div>
              <div className="kf-kv">
                <span>上次校验</span>
                <strong>{formatTime(checkpointInfo?.updatedAt)}</strong>
              </div>
              <Space wrap>
                {Object.entries(health.data?.checks ?? {}).map(([name, state]) => (
                  <Tag key={name} color={state === 'UP' ? 'success' : 'error'}>
                    {name} · {state}
                  </Tag>
                ))}
              </Space>
              <Typography.Text type="secondary" className="kf-hint">
                审计不可用 → 敏感操作 503 KF-4001；Redis 不可用 → 认证/限流 503 KF-4002。
              </Typography.Text>
            </Space>
          </Card>
        </Col>
      </Row>

      <Card title="快速路径" variant="borderless" className="kf-quick-card">
        <Row gutter={[12, 12]}>
          {role === 'ADMIN' ? (
            <>
              <Col xs={24} md={12}>
                <Button block className="kf-quick" onClick={() => navigate('/keys')}>
                  <strong>创建 SM4 密钥</strong>
                  <span>名称、用途、配额、ACL</span>
                </Button>
              </Col>
              <Col xs={24} md={12}>
                <Button block className="kf-quick" onClick={() => navigate('/admin/users')}>
                  <strong>添加用户</strong>
                  <span>USER / AUDITOR 与初始口令</span>
                </Button>
              </Col>
            </>
          ) : null}
          {role === 'USER' ? (
            <Col xs={24} md={12}>
              <Button block className="kf-quick" onClick={() => navigate('/crypto')}>
                <strong>加密一条数据</strong>
                <span>SM4-GCM 信封 + AAD</span>
              </Button>
            </Col>
          ) : null}
          {role === 'AUDITOR' ? (
            <Col xs={24} md={12}>
              <Button block className="kf-quick" onClick={() => navigate('/audit')}>
                <strong>校验审计链</strong>
                <span>全量/增量 · 定位首个坏记录</span>
              </Button>
            </Col>
          ) : null}
        </Row>
      </Card>
    </>
  );
}
