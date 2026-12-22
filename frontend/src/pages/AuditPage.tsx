/**
 * 审计日志页：按条件查询只追加的审计事件，并以右侧抽屉查看单条详情。
 *
 * 数据来源：queryKey ['audit', 'events', severity, action, outcome, page]
 * → api.auditEvents({ severity?, action?, outcome?, page: page - 1, size: 20 })；
 * 选择“全部”的筛选项不传对应参数，接口页码从 0 开始。
 *
 * 可见范围由后端决定：USER 仅能看到 actorId 或 ownerId 为自己的事件，
 * ADMIN/AUDITOR 可看到全部事件；页面顶部描述只做角色文案提示。
 *
 * 严重度：L1 常规、L2 重要、L3 高危、L4 严重。
 * 结果：SUCCESS 表示成功；DENIED 表示被拒绝（errorCode 说明原因）。
 * 当前后端只写入 SUCCESS/DENIED，FAILED 仅存在于类型和筛选项中。
 *
 * 交互：筛选变化回到第 1 页；每页 20 条；点击行打开详情抽屉，
 * Esc、遮罩或关闭按钮收起；详情直接使用列表行数据，不额外请求单条接口。
 */
import {
  ArrowClockwise,
  ArrowCounterClockwise,
  Eye,
  ListMagnifyingGlass,
  Warning,
  X,
} from '@phosphor-icons/react';
import { useQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { AuditEvent } from '../api/types';
import { useAuth } from '../auth';
import { CodeBlock } from '../components/CodeBlock';
import { PageHeader } from '../components/PageHeader';
import { Pagination } from '../components/Pagination';
import { StatusBadge } from '../components/StatusBadge';
import { formatTime, shortHash } from '../lib/format';
import { AUDIT_ACTIONS, AUDIT_OUTCOMES, AUDIT_SEVERITIES } from '../lib/labels';

/**
 * 审计日志主组件：维护三个筛选条件、页码、当前选中事件以及详情抽屉的 Esc 关闭行为。
 * 可见性过滤由后端按当前用户角色完成，前端只负责发送筛选和渲染返回结果。
 */
export function AuditPage() {
  const { user } = useAuth();
  // 筛选项默认 ALL（不过滤）；page 是 1-based UI 页码，请求时减 1 转为接口页码。
  const [severity, setSeverity] = useState('ALL');
  const [action, setAction] = useState('ALL');
  const [outcome, setOutcome] = useState('ALL');
  const [page, setPage] = useState(1);
  // 当前打开详情的审计事件；直接使用列表中的完整行对象渲染抽屉。
  const [selected, setSelected] = useState<AuditEvent | null>(null);

  // 任一筛选或页码进入 queryKey，变化时自动重新请求；ALL 对应不传该筛选参数。
  const events = useQuery({
    queryKey: ['audit', 'events', severity, action, outcome, page],
    queryFn: () =>
      api.auditEvents({
        severity: severity === 'ALL' ? undefined : severity,
        action: action === 'ALL' ? undefined : action,
        outcome: outcome === 'ALL' ? undefined : outcome,
        page: page - 1,
        size: 20,
      }),
  });

  // 详情抽屉打开期间监听 Esc 关闭，关闭后移除键盘监听。
  useEffect(() => {
    if (!selected) return;
    function onKey(event: KeyboardEvent) {
      if (event.key === 'Escape') setSelected(null);
    }
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [selected]);

  // 列表数据尚未返回时按空数组处理，由 isLoading 与 rows.length 分支展示加载/空态。
  const rows = events.data?.items ?? [];

  return (
    <>
      <PageHeader
        eyebrow="AUDIT"
        title="审计日志"
        description={user?.role === 'USER' ? '仅显示与自己相关的记录' : '全部只追加事件'}
        extra={
          <>
            {/* 刷新当前查询，保留筛选条件和页码。 */}
            <span className="tooltip tooltip-bottom" data-tip="刷新">
              <button
                type="button"
                className="btn btn-circle btn-ghost btn-sm"
                onClick={() => events.refetch()}
                aria-label="刷新"
              >
                <ArrowClockwise size={17} className={events.isFetching ? 'animate-spin' : ''} />
              </button>
            </span>
            {/* 重置三个筛选并回到第 1 页，queryKey 变化后重新请求。 */}
            <button
              type="button"
              className="btn btn-ghost btn-sm gap-1.5"
              onClick={() => {
                setSeverity('ALL');
                setAction('ALL');
                setOutcome('ALL');
                setPage(1);
              }}
            >
              <ArrowCounterClockwise size={15} /> 重置
            </button>
          </>
        }
      />

      {events.isError ? (
        <div role="alert" className="alert alert-error mb-4 text-sm">
          <Warning size={18} weight="fill" />
          <span>{errorText(events.error)}</span>
        </div>
      ) : null}

      <section className="kf-card overflow-hidden">
        {/* 筛选栏：级别/动作/结果任一变化都会重置到第 1 页，避免页码越界。 */}
        <div className="flex flex-wrap items-center gap-2.5 border-b border-base-300 px-4 py-3.5">
          <select
            className="select select-bordered select-sm"
            value={severity}
            aria-label="级别筛选"
            onChange={(event) => {
              setSeverity(event.target.value);
              setPage(1);
            }}
          >
            <option value="ALL">全部级别</option>
            {AUDIT_SEVERITIES.map((value) => (
              <option key={value} value={value}>
                {value}
              </option>
            ))}
          </select>
          <select
            className="select select-bordered select-sm sm:min-w-52"
            value={action}
            aria-label="动作筛选"
            onChange={(event) => {
              setAction(event.target.value);
              setPage(1);
            }}
          >
            <option value="ALL">全部动作</option>
            {AUDIT_ACTIONS.map((value) => (
              <option key={value} value={value}>
                {value}
              </option>
            ))}
          </select>
          <select
            className="select select-bordered select-sm"
            value={outcome}
            aria-label="结果筛选"
            onChange={(event) => {
              setOutcome(event.target.value);
              setPage(1);
            }}
          >
            <option value="ALL">全部结果</option>
            {AUDIT_OUTCOMES.map((value) => (
              <option key={value} value={value}>
                {value}
              </option>
            ))}
          </select>
          <span className="ml-auto rounded-full border border-base-300 bg-base-200/60 px-2.5 py-1 text-[11px] text-base-content/55">
            {events.data?.total ?? 0} 条
          </span>
        </div>

        <div className="overflow-x-auto">
          {/* 列表由后端按 seq 倒序返回；点击整行打开右侧详情抽屉。 */}
          <table className="table kf-table table-sm">
            <thead>
              <tr>
                <th>SEQ</th>
                <th>时间</th>
                <th>级别</th>
                <th>动作</th>
                <th>主体</th>
                <th>资源</th>
                <th>结果</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {events.isLoading ? (
                <tr>
                  <td colSpan={8} className="py-10 text-center">
                    <span className="loading loading-spinner loading-sm" />
                  </td>
                </tr>
              ) : rows.length === 0 ? (
                <tr>
                  <td colSpan={8} className="py-12 text-center">
                    <div className="flex flex-col items-center gap-2 text-base-content/40">
                      <ListMagnifyingGlass size={28} weight="duotone" />
                      <span className="text-sm">暂无审计事件</span>
                    </div>
                  </td>
                </tr>
              ) : (
                rows.map((row: AuditEvent) => (
                  <tr
                    key={row.seq}
                    className="cursor-pointer hover:bg-base-200/50"
                    onClick={() => setSelected(row)}
                  >
                    <td className="font-mono text-xs text-base-content/55">#{row.seq}</td>
                    <td className="whitespace-nowrap text-xs text-base-content/60">{formatTime(row.ts)}</td>
                    <td>
                      <StatusBadge value={row.severity} />
                    </td>
                    <td className="font-mono text-xs">{row.action}</td>
                    <td>
                      <div className="flex flex-col gap-0.5">
                        <span className="text-xs">{row.actorRole ?? '—'}</span>
                        <span className="font-mono text-[11px] text-base-content/45">
                          {shortHash(row.actorId, 12)}
                        </span>
                      </div>
                    </td>
                    <td>
                      <div className="flex flex-col gap-0.5">
                        <span className="text-xs">{row.resourceType ?? '—'}</span>
                        <span className="font-mono text-[11px] text-base-content/45">
                          {shortHash(row.resourceId, 12)}
                        </span>
                      </div>
                    </td>
                    <td>
                      <div className="flex flex-wrap items-center gap-1.5">
                        <StatusBadge value={row.outcome} />
                        {row.errorCode ? (
                          <span className="font-mono text-[11px] text-base-content/45">{row.errorCode}</span>
                        ) : null}
                        {row.adminOverride ? (
                          <span className="badge badge-warning badge-sm">代操作</span>
                        ) : null}
                      </div>
                    </td>
                    <td>
                      <span className="tooltip tooltip-left" data-tip="查看详情">
                        <span className="btn btn-circle btn-ghost btn-sm" aria-hidden="true">
                          <Eye size={16} />
                        </span>
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        <div className="px-4 pb-3.5">
          <Pagination page={page} pageSize={20} total={events.data?.total ?? 0} onChange={setPage} />
        </div>
      </section>

      {/* 事件详情抽屉：展示选中行的完整字段和 detail JSON，不调用单条详情接口。 */}
      {selected ? (
        <div
          className="fixed inset-0 z-50 flex justify-end kf-fade-in"
          role="dialog"
          aria-modal="true"
          aria-label="审计事件详情"
        >
          <button
            type="button"
            aria-label="关闭详情"
            className="absolute inset-0 bg-black/30"
            onClick={() => setSelected(null)}
          />
          <aside className="kf-drawer-enter relative flex h-full w-full max-w-xl flex-col bg-base-100 shadow-2xl">
            <div className="flex items-center justify-between border-b border-base-300 px-5 py-4">
              <div>
                <div className="text-[10px] font-semibold uppercase tracking-[0.14em] text-primary">
                  AUDIT EVENT
                </div>
                <h2 className="text-base font-semibold">事件 #{selected.seq}</h2>
              </div>
              <button
                type="button"
                className="btn btn-circle btn-ghost btn-sm"
                onClick={() => setSelected(null)}
                aria-label="关闭详情"
              >
                <X size={18} />
              </button>
            </div>
            <div className="flex-1 overflow-y-auto p-5">
              <dl className="grid gap-x-5 gap-y-3 rounded-xl border border-base-300 bg-base-200/40 p-4 text-xs sm:grid-cols-2">
                <div>
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    时间
                  </dt>
                  <dd className="mt-0.5">{formatTime(selected.ts)}</dd>
                </div>
                <div>
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    动作
                  </dt>
                  <dd className="mt-0.5 font-mono">{selected.action}</dd>
                </div>
                <div>
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    级别 / 结果
                  </dt>
                  <dd className="mt-1 flex flex-wrap gap-1.5">
                    <StatusBadge value={selected.severity} />
                    <StatusBadge value={selected.outcome} />
                    {selected.errorCode ? (
                      <span className="badge badge-ghost badge-sm font-mono">{selected.errorCode}</span>
                    ) : null}
                  </dd>
                </div>
                <div>
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    主体
                  </dt>
                  <dd className="mt-0.5">
                    {selected.actorRole ?? '—'} · <span className="font-mono">{selected.actorId ?? '—'}</span>
                  </dd>
                </div>
                <div>
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    资源
                  </dt>
                  <dd className="mt-0.5">
                    {selected.resourceType ?? '—'} ·{' '}
                    <span className="font-mono">{selected.resourceId ?? '—'}</span>
                  </dd>
                </div>
                <div>
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    所有者
                  </dt>
                  <dd className="mt-0.5 font-mono">{selected.ownerId ?? '—'}</dd>
                </div>
                <div>
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    客户端 IP
                  </dt>
                  <dd className="mt-0.5 font-mono">{selected.clientIp ?? '—'}</dd>
                </div>
                <div>
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    requestId
                  </dt>
                  <dd className="mt-0.5 break-all font-mono">{selected.requestId ?? '—'}</dd>
                </div>
                <div className="sm:col-span-2">
                  <dt className="text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
                    代操作
                  </dt>
                  <dd className="mt-0.5">{selected.adminOverride ? '是（管理员代操作）' : '否'}</dd>
                </div>
              </dl>
              <div className="mt-4">
                <CodeBlock
                  label="detail"
                  value={JSON.stringify(selected.detail ?? {}, null, 2)}
                  empty="{}"
                  minHeight={140}
                />
              </div>
            </div>
          </aside>
        </div>
      ) : null}
    </>
  );
}
