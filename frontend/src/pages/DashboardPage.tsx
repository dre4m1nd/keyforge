/**
 * 系统概览页：聚合展示可见密钥统计、最近审计事件、算法策略与配额用量。
 * 数据来源：['keys', 'all']（api.keys，最多取 200 条）、['audit', 'recent']（api.auditEvents 前 6 条）、
 * ['algorithms']（api.algorithms）。这些 queryKey 与密钥管理页共享缓存，变更后由各操作页 invalidate ['keys'] 刷新。
 * 权限规则：AUDITOR 仅能查看审计与概览，隐藏密码运算与创建入口；仅 ADMIN 显示算法策略管理与用户管理入口。
 */
import {
  ArrowRight,
  CheckCircle,
  Key,
  ListMagnifyingGlass,
  LockKey,
  LockSimple,
  Sliders,
  UsersThree,
  Warning,
} from '@phosphor-icons/react';
import { useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from '@tanstack/react-router';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { AuditEvent } from '../api/types';
import { useAuth } from '../auth';
import { PageHeader } from '../components/PageHeader';
import { StatusBadge } from '../components/StatusBadge';
import { formatTime, shortHash } from '../lib/format';

export function DashboardPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  // 列表页同样使用 ['keys', 'all']，故任意操作后 invalidate ['keys'] 前缀即可同步本页概览数据。
  const keysQuery = useQuery({ queryKey: ['keys', 'all'], queryFn: () => api.keys({ size: 200 }) });
  const auditQuery = useQuery({
    queryKey: ['audit', 'recent'],
    queryFn: () => api.auditEvents({ page: 0, size: 6 }),
  });
  const algorithmsQuery = useQuery({ queryKey: ['algorithms'], queryFn: () => api.algorithms() });

  if (!user) return null;

  const keys = keysQuery.data?.items ?? [];
  const activeKeys = keys.filter((key) => key.state === 'ACTIVE').length;
  const frozenKeys = keys.filter((key) => key.frozen).length;
  // 配额告警：仅统计 limit > 0 的密钥，使用率达到 80% 即计入；totalKeys 优先取服务端分页总数。
  const quotaAlerts = keys.filter(
    (key) => key.quotaLimit > 0 && key.quotaUsed / key.quotaLimit >= 0.8,
  ).length;
  const totalKeys = keysQuery.data?.total ?? keys.length;
  const algorithms = algorithmsQuery.data ?? [];
  const disabledAlgorithms = algorithms.filter((item) => !item.enabled).length;

  // 四张统计卡：告警/冻结数量为 0 时弱化配色，非 0 时用语义色突出。
  const stats = [
    {
      label: '可见密钥',
      value: totalKeys,
      suffix: '把',
      icon: Key,
      tone: 'bg-primary/10 text-primary',
    },
    {
      label: '活跃密钥',
      value: activeKeys,
      suffix: '把',
      icon: CheckCircle,
      tone: 'bg-success/10 text-success',
    },
    {
      label: '配额告警',
      value: quotaAlerts,
      suffix: '把',
      icon: Warning,
      tone: quotaAlerts > 0 ? 'bg-warning/10 text-warning' : 'bg-base-200 text-base-content/40',
    },
    {
      label: '冻结密钥',
      value: frozenKeys,
      suffix: '把',
      icon: LockSimple,
      tone: frozenKeys > 0 ? 'bg-error/10 text-error' : 'bg-base-200 text-base-content/40',
    },
  ];

  return (
    <>
      {/* 页头快捷入口：AUDITOR 不展示密码运算，避免进入无权限功能。 */}
      <PageHeader
        eyebrow="DASHBOARD"
        title="系统概览"
        description="密钥、配额与审计摘要"
        extra={
          <>
            <Link to="/keys" className="btn btn-ghost btn-sm gap-1.5">
              <Key size={16} /> 密钥
            </Link>
            {user.role !== 'AUDITOR' ? (
              <Link to="/crypto" className="btn btn-primary btn-sm gap-1.5">
                <LockKey size={16} /> 密码运算
              </Link>
            ) : null}
          </>
        }
      />

      {keysQuery.isError ? (
        <div role="alert" className="alert alert-error mb-4 text-sm">
          <Warning size={18} weight="fill" />
          <span>{errorText(keysQuery.error)}</span>
        </div>
      ) : null}

      <div className="mb-4 grid gap-3.5 sm:grid-cols-2 xl:grid-cols-4">
        {stats.map((stat) => {
          const StatIcon = stat.icon;
          return (
            <div key={stat.label} className="kf-card p-4">
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-base-content/55">{stat.label}</span>
                <span className={`grid h-8 w-8 place-items-center rounded-xl ${stat.tone}`}>
                  <StatIcon size={17} weight="duotone" />
                </span>
              </div>
              <div className="mt-2 flex items-baseline gap-1.5">
                <span className="text-[28px] font-semibold leading-none tracking-tight">{stat.value}</span>
                <span className="text-xs text-base-content/45">{stat.suffix}</span>
              </div>
            </div>
          );
        })}
      </div>

      <div className="mb-4 grid gap-3.5 xl:grid-cols-[1.5fr_1fr]">
        <section className="kf-card overflow-hidden">
          <div className="flex items-center justify-between border-b border-base-300 px-4.5 px-4 py-3.5">
            <h2 className="text-[15px] font-semibold">最近审计事件</h2>
            <Link to="/audit" className="btn btn-ghost btn-xs gap-1 text-primary">
              全部 <ArrowRight size={13} />
            </Link>
          </div>
          {auditQuery.isError ? (
            <div className="alert alert-error m-4 text-sm">
              <Warning size={18} weight="fill" />
              <span>{errorText(auditQuery.error)}</span>
            </div>
          ) : null}
          <div className="overflow-x-auto">
            <table className="table kf-table table-sm">
              <thead>
                <tr>
                  <th>SEQ</th>
                  <th>时间</th>
                  <th>动作</th>
                  <th>主体</th>
                  <th>结果</th>
                </tr>
              </thead>
              <tbody>
                {auditQuery.isLoading ? (
                  <tr>
                    <td colSpan={5} className="py-8 text-center">
                      <span className="loading loading-spinner loading-sm" />
                    </td>
                  </tr>
                ) : (auditQuery.data?.items ?? []).length === 0 ? (
                  <tr>
                    <td colSpan={5} className="py-8 text-center text-sm text-base-content/45">
                      暂无审计事件
                    </td>
                  </tr>
                ) : (
                  // 审计摘要行仅作跳转入口，完整筛选与详情在 /audit 页面。
                  (auditQuery.data?.items ?? []).map((event: AuditEvent) => (
                    <tr
                      key={event.seq}
                      className="cursor-pointer hover:bg-base-200/60"
                      onClick={() => navigate({ to: '/audit' })}
                    >
                      <td className="font-mono text-xs text-base-content/60">#{event.seq}</td>
                      <td className="whitespace-nowrap text-xs text-base-content/60">
                        {formatTime(event.ts)}
                      </td>
                      <td className="font-mono text-xs">{event.action}</td>
                      <td>
                        <span className="font-mono text-xs text-base-content/60">
                          {shortHash(event.actorId, 8)}
                        </span>
                      </td>
                      <td>
                        <div className="flex items-center gap-1.5">
                          <StatusBadge value={event.outcome} />
                          {event.errorCode ? (
                            <span className="font-mono text-[11px] text-base-content/45">
                              {event.errorCode}
                            </span>
                          ) : null}
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </section>

        <div className="flex flex-col gap-3.5">
          <section className="kf-card p-4">
            <div className="mb-3 flex items-center justify-between">
              <h2 className="text-[15px] font-semibold">算法策略</h2>
              {/* 仅 ADMIN 可进入算法策略管理，其他角色只读查看启用状态。 */}
              {user.role === 'ADMIN' ? (
                <Link to="/admin/algorithms" className="btn btn-ghost btn-xs gap-1 text-primary">
                  管理 <ArrowRight size={13} />
                </Link>
              ) : null}
            </div>
            {algorithmsQuery.isError ? (
              <div className="alert alert-error text-xs">
                <Warning size={16} />
                <span>{errorText(algorithmsQuery.error)}</span>
              </div>
            ) : (
              <div className="flex flex-col gap-2">
                {(algorithms.length === 0 ? [] : algorithms).map((item) => (
                  <div
                    key={item.algorithm}
                    className="flex items-center justify-between rounded-xl border border-base-300 bg-base-200/40 px-3 py-2.5"
                  >
                    <div className="flex items-center gap-2">
                      <Sliders size={16} className="text-base-content/45" />
                      <span className="font-mono text-[13px] font-semibold">{item.algorithm}</span>
                    </div>
                    <StatusBadge value={item.enabled ? 'ENABLED' : 'DISABLED'} />
                  </div>
                ))}
                {algorithms.length === 0 && !algorithmsQuery.isLoading ? (
                  <span className="text-xs text-base-content/45">暂无策略</span>
                ) : null}
                {disabledAlgorithms > 0 ? (
                  <div role="alert" className="alert alert-warning mt-1 py-2 text-xs">
                    <Warning size={15} weight="fill" />
                    <span>{disabledAlgorithms} 个算法已停用</span>
                  </div>
                ) : null}
              </div>
            )}
          </section>

          <section className="kf-card p-4">
            <h2 className="mb-3 text-[15px] font-semibold">配额使用</h2>
            <div className="flex flex-col gap-3">
              {keys.slice(0, 4).map((key) => {
                // limit 为 0 视为不限制/无配额展示；进度条封顶 100%，80% 起黄色、满额红色。
                const percent =
                  key.quotaLimit > 0 ? Math.min(100, Math.round((key.quotaUsed / key.quotaLimit) * 100)) : 0;
                return (
                  <div key={key.id}>
                    <div className="mb-1 flex items-center justify-between gap-2 text-xs">
                      <span className="truncate font-medium">{key.name}</span>
                      <span className="shrink-0 text-base-content/45">
                        {key.quotaUsed.toLocaleString()} / {key.quotaLimit.toLocaleString()}
                      </span>
                    </div>
                    <div className="h-1.5 overflow-hidden rounded-full bg-base-300">
                      <div
                        className={`h-full rounded-full ${percent >= 100 ? 'bg-error' : percent >= 80 ? 'bg-warning' : 'bg-primary'}`}
                        style={{ width: `${percent}%` }}
                      />
                    </div>
                  </div>
                );
              })}
              {keys.length === 0 && !keysQuery.isLoading ? (
                <span className="text-xs text-base-content/45">暂无密钥</span>
              ) : null}
            </div>
          </section>
        </div>
      </div>

      {/* 快速入口按角色裁剪：AUDITOR 无创建/运算入口，ADMIN 额外可见用户管理。 */}
      <section className="kf-card p-4">
        <h2 className="mb-3 text-[15px] font-semibold">快速入口</h2>
        <div className="grid gap-2.5 sm:grid-cols-2 xl:grid-cols-4">
          {user.role !== 'AUDITOR' ? (
            <Link
              to="/keys"
              className="flex items-center gap-3 rounded-xl border border-base-300 bg-base-200/40 p-3.5 transition-colors hover:border-primary hover:bg-primary/5"
            >
              <span className="grid h-9 w-9 place-items-center rounded-xl bg-primary/10 text-primary">
                <Key size={18} weight="duotone" />
              </span>
              <span className="text-sm font-semibold">创建密钥</span>
            </Link>
          ) : null}
          {user.role !== 'AUDITOR' ? (
            <Link
              to="/crypto"
              className="flex items-center gap-3 rounded-xl border border-base-300 bg-base-200/40 p-3.5 transition-colors hover:border-primary hover:bg-primary/5"
            >
              <span className="grid h-9 w-9 place-items-center rounded-xl bg-primary/10 text-primary">
                <LockKey size={18} weight="duotone" />
              </span>
              <span className="text-sm font-semibold">密码运算</span>
            </Link>
          ) : null}
          {user.role === 'ADMIN' ? (
            <Link
              to="/admin/users"
              className="flex items-center gap-3 rounded-xl border border-base-300 bg-base-200/40 p-3.5 transition-colors hover:border-primary hover:bg-primary/5"
            >
              <span className="grid h-9 w-9 place-items-center rounded-xl bg-primary/10 text-primary">
                <UsersThree size={18} weight="duotone" />
              </span>
              <span className="text-sm font-semibold">用户管理</span>
            </Link>
          ) : null}
          <Link
            to="/audit"
            className="flex items-center gap-3 rounded-xl border border-base-300 bg-base-200/40 p-3.5 transition-colors hover:border-primary hover:bg-primary/5"
          >
            <span className="grid h-9 w-9 place-items-center rounded-xl bg-primary/10 text-primary">
              <ListMagnifyingGlass size={18} weight="duotone" />
            </span>
            <span className="text-sm font-semibold">审计日志</span>
          </Link>
        </div>
      </section>
    </>
  );
}
