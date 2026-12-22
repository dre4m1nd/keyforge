/**
 * 用户管理页（仅 ADMIN 可访问，路由层 RoleGate 已限制）。
 *
 * 职责：账号列表与筛选/分页、创建审计员（AUDITOR）、封禁/解封账号、调整用户总额度。
 *
 * 数据来源：
 * - 列表：useQuery queryKey 为 ['users', 'list', roleFilter, stateFilter, page]，
 *   queryFn 调用 api.users({ role, state, page: page - 1, size: 20 })（后端分页从 0 开始）。
 * - 写操作：api.createStaff（固定 role=AUDITOR，首次登录强制改密）、api.banUser
 *   （原因必填，封禁会立即踢出会话并冻结名下密钥运算）、api.unbanUser、api.updateUserQuota
 *   （修改用户总额度上限）。每次写成功后通过 refresh() invalidateQueries(['users']) 刷新列表。
 *
 * 关键规则：ADMIN 账号受系统保护，不显示调整额度/封禁按钮；筛选条件变化时重置 page=1；
 * 封禁使用带原因表单的 UserActionModal，解封使用独立确认弹窗后直接调用接口。
 */
import {
  LockSimple,
  LockSimpleOpen,
  PencilSimple,
  Prohibit,
  UserPlus,
  UsersThree,
  Warning,
  WarningCircle,
} from '@phosphor-icons/react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { User } from '../api/types';
import { useAuth } from '../auth';
import { Field } from '../components/Field';
import { Modal } from '../components/Modal';
import { PageHeader } from '../components/PageHeader';
import { Pagination } from '../components/Pagination';
import { QuotaBar } from '../components/QuotaBar';
import { RoleBadge, StatusBadge } from '../components/StatusBadge';
import { useToast } from '../components/Toast';
import { formatTime, shortHash } from '../lib/format';
import { passwordPolicyError, usernameError } from '../lib/validation';

// 当前打开的模态框动作：创建审计员 / 对某个用户封禁 / 调整某用户总额度；null 表示关闭
type UserAction = { kind: 'create' } | { kind: 'ban'; user: User } | { kind: 'quota'; user: User } | null;

// 用户管理页主组件：维护筛选/分页状态与各类操作弹窗，并展示账号表格
export function UsersPage() {
  const { user } = useAuth();
  const toast = useToast();
  const queryClient = useQueryClient();
  // 列表筛选与分页状态；任意筛选变化都会把页码重置为 1
  const [roleFilter, setRoleFilter] = useState('ALL');
  const [stateFilter, setStateFilter] = useState('ALL');
  const [page, setPage] = useState(1); // 前端页码从 1 开始
  // 任一操作模态框的目标（创建/封禁/额度），null 即关闭
  const [action, setAction] = useState<UserAction>(null);
  // 解封确认弹窗的目标用户与提交中状态
  const [unbanTarget, setUnbanTarget] = useState<User | null>(null);
  const [unbanning, setUnbanning] = useState(false);

  // 用户列表查询：筛选参数以 'ALL' 表示不传该过滤条件；page 转成后端 0-based 页码
  // queryKey 包含筛选与分页，条件变化会自动重新请求
  const usersQuery = useQuery({
    queryKey: ['users', 'list', roleFilter, stateFilter, page],
    queryFn: () =>
      api.users({
        role: roleFilter === 'ALL' ? undefined : roleFilter,
        state: stateFilter === 'ALL' ? undefined : stateFilter,
        page: page - 1,
        size: 20,
      }),
  });

  // 写操作成功后失效所有用户列表查询（前缀匹配 ['users']）
  async function refresh() {
    await queryClient.invalidateQueries({ queryKey: ['users'] });
  }

  // 解封确认弹窗提交：解封后关闭弹窗、提示并刷新列表
  async function confirmUnban() {
    if (!unbanTarget) return;
    setUnbanning(true);
    try {
      await api.unbanUser(unbanTarget.id);
      toast.success('账号已解封');
      setUnbanTarget(null);
      await refresh();
    } catch (error) {
      toast.error(errorText(error));
    } finally {
      setUnbanning(false);
    }
  }

  const rows = usersQuery.data?.items ?? [];

  return (
    <>
      <PageHeader
        eyebrow="USERS"
        title="用户管理"
        description="封禁即踢出会话并冻结其密钥运算"
        extra={
          <button
            type="button"
            className="btn btn-primary btn-sm gap-1.5"
            onClick={() => setAction({ kind: 'create' })}
          >
            <UserPlus size={16} /> 创建审计员
          </button>
        }
      />

      <div role="note" className="alert alert-info mb-4 py-2.5 text-xs">
        <WarningCircle size={16} weight="fill" />
        <span>普通用户在登录页自助注册；此处仅创建 AUDITOR</span>
      </div>

      {usersQuery.isError ? (
        <div role="alert" className="alert alert-error mb-4 text-sm">
          <Warning size={18} weight="fill" />
          <span>{errorText(usersQuery.error)}</span>
        </div>
      ) : null}

      <section className="kf-card overflow-hidden">
        <div className="flex flex-wrap items-center gap-2.5 border-b border-base-300 px-4 py-3.5">
          <select
            className="select select-bordered select-sm"
            value={roleFilter}
            aria-label="角色筛选"
            onChange={(event) => {
              // 切换角色筛选时回到第 1 页，避免停留在越界页码
              setRoleFilter(event.target.value);
              setPage(1);
            }}
          >
            <option value="ALL">全部角色</option>
            <option value="USER">USER</option>
            <option value="AUDITOR">AUDITOR</option>
            <option value="ADMIN">ADMIN</option>
          </select>
          <select
            className="select select-bordered select-sm"
            value={stateFilter}
            aria-label="状态筛选"
            onChange={(event) => {
              // 切换状态筛选（ACTIVE/BANNED）时同样重置分页
              setStateFilter(event.target.value);
              setPage(1);
            }}
          >
            <option value="ALL">全部状态</option>
            <option value="ACTIVE">ACTIVE</option>
            <option value="BANNED">BANNED</option>
          </select>
          <span className="ml-auto rounded-full border border-base-300 bg-base-200/60 px-2.5 py-1 text-[11px] text-base-content/55">
            {usersQuery.data?.total ?? 0} 个账号
          </span>
        </div>

        <div className="overflow-x-auto">
          <table className="table kf-table table-sm">
            <thead>
              <tr>
                <th>用户名</th>
                <th>角色</th>
                <th>状态</th>
                <th>配额</th>
                <th>口令</th>
                <th>创建时间</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {usersQuery.isLoading ? (
                <tr>
                  <td colSpan={7} className="py-10 text-center">
                    <span className="loading loading-spinner loading-sm" />
                  </td>
                </tr>
              ) : rows.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center">
                    <div className="flex flex-col items-center gap-2 text-base-content/40">
                      <UsersThree size={28} weight="duotone" />
                      <span className="text-sm">暂无匹配账号</span>
                    </div>
                  </td>
                </tr>
              ) : (
                rows.map((row: User) => (
                  <tr key={row.id} className="hover:bg-base-200/50">
                    <td>
                      <div className="flex flex-col gap-0.5">
                        <div className="flex items-center gap-1.5">
                          <span className="font-semibold">{row.username}</span>
                          {row.id === user?.id ? (
                            <span className="badge badge-primary badge-sm">当前</span>
                          ) : null}
                        </div>
                        <span className="font-mono text-[11px] text-base-content/45">{row.id}</span>
                      </div>
                    </td>
                    <td>
                      <RoleBadge role={row.role} />
                    </td>
                    <td>
                      <div className="flex flex-col items-start gap-1">
                        <StatusBadge value={row.state} />
                        {row.banReason ? (
                          <span className="text-[11px] text-base-content/50">原因：{row.banReason}</span>
                        ) : null}
                        {row.bannedAt ? (
                          <span className="text-[11px] text-base-content/40">{formatTime(row.bannedAt)}</span>
                        ) : null}
                      </div>
                    </td>
                    <td className="min-w-44">
                      <QuotaBar used={row.quotaUsed} limit={row.quotaLimit} />
                    </td>
                    <td>
                      {row.mustChangePassword ? (
                        <span className="badge badge-warning badge-sm gap-1">
                          <LockSimple size={11} weight="fill" /> 需改密
                        </span>
                      ) : (
                        <span className="text-xs text-base-content/45">正常</span>
                      )}
                    </td>
                    <td className="whitespace-nowrap text-[11px] text-base-content/55">
                      {formatTime(row.createdAt)}
                    </td>
                    <td>
                      {/* ADMIN 账号不可封禁或改额度，仅显示系统保护锁定图标 */}
                      {row.role === 'ADMIN' ? (
                        <span className="tooltip tooltip-left" data-tip="系统保护">
                          <span className="btn btn-circle btn-ghost btn-sm pointer-events-none text-base-content/35">
                            <LockSimple size={16} />
                          </span>
                        </span>
                      ) : (
                        <div className="flex items-center gap-1">
                          <span className="tooltip tooltip-top" data-tip="调整额度">
                            <button
                              type="button"
                              className="btn btn-circle btn-ghost btn-sm"
                              aria-label={`调整 ${row.username} 额度`}
                              onClick={() => setAction({ kind: 'quota', user: row })}
                            >
                              <PencilSimple size={16} />
                            </button>
                          </span>
                          {/* 已封禁账号显示解封入口（走确认弹窗）；正常账号显示封禁入口（走带原因表单） */}
                          {row.state === 'BANNED' ? (
                            <span className="tooltip tooltip-top" data-tip="解封">
                              <button
                                type="button"
                                className="btn btn-circle btn-ghost btn-sm text-success"
                                aria-label={`解封 ${row.username}`}
                                onClick={() => setUnbanTarget(row)}
                              >
                                <LockSimpleOpen size={16} />
                              </button>
                            </span>
                          ) : (
                            <span className="tooltip tooltip-top" data-tip="封禁">
                              <button
                                type="button"
                                className="btn btn-circle btn-ghost btn-sm text-error"
                                aria-label={`封禁 ${row.username}`}
                                onClick={() => setAction({ kind: 'ban', user: row })}
                              >
                                <Prohibit size={16} />
                              </button>
                            </span>
                          )}
                        </div>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        <div className="px-4 pb-3.5">
          <Pagination page={page} pageSize={20} total={usersQuery.data?.total ?? 0} onChange={setPage} />
        </div>
      </section>

      {/* key 由动作类型与目标用户组成，切换目标时强制重建弹窗以重置表单状态 */}
      <UserActionModal
        key={action ? `${action.kind}-${action.kind !== 'create' ? action.user.id : ''}` : 'none'}
        action={action}
        onClose={() => setAction(null)}
        onDone={async (text) => {
          toast.success(text);
          setAction(null);
          await refresh();
        }}
      />

      <Modal
        open={Boolean(unbanTarget)}
        title={unbanTarget ? `解封账号 ${unbanTarget.username}` : '解封账号'}
        onClose={() => setUnbanTarget(null)}
        footer={
          <>
            <button type="button" className="btn btn-ghost btn-sm" onClick={() => setUnbanTarget(null)}>
              取消
            </button>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={unbanning}
              onClick={confirmUnban}
            >
              {unbanning ? (
                <span className="loading loading-spinner loading-xs" />
              ) : (
                <LockSimpleOpen size={15} />
              )}
              确认解封
            </button>
          </>
        }
      >
        <div role="note" className="alert alert-info text-xs">
          <WarningCircle size={16} weight="fill" />
          <span>解封后该账号可重新登录，其密钥恢复运算（全局算法策略仍生效）</span>
        </div>
      </Modal>
    </>
  );
}

/**
 * 用户操作弹窗：按 action.kind 切换三种表单
 * - create：创建 AUDITOR 账号，校验用户名/口令策略/两次口令一致；新账号首次登录须强制改密
 * - ban：封禁账号，必须填写至少 4 个字符的原因；提交后账号被踢下线且其密钥冻结
 * - quota：调整用户总额度上限，不允许负数；已用额度与当前上限仅供参考展示
 */
function UserActionModal({
  action,
  onClose,
  onDone,
}: {
  action: UserAction;
  onClose: () => void;
  onDone: (text: string) => Promise<void>;
}) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [reason, setReason] = useState('');
  // 表单字段（仅对应 kind 生效）；额度初始值取目标用户当前上限
  const [limit, setLimit] = useState(action && action.kind === 'quota' ? action.user.quotaLimit : 0);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  if (!action) return null;

  const title =
    action.kind === 'create'
      ? '创建审计员'
      : action.kind === 'ban'
        ? `封禁账号 ${action.user.username}`
        : `调整额度 · ${action.user.username}`;

  // 统一提交入口：先按动作类型做前端校验，再调用对应 API 并通过 onDone 通知父组件
  async function submit() {
    if (!action) return;
    setError(null);
    if (action.kind === 'create') {
      const nameIssue = usernameError(username.trim());
      if (nameIssue) {
        setError(nameIssue);
        return;
      }
      const policy = passwordPolicyError(username.trim(), password);
      if (policy) {
        setError(policy);
        return;
      }
      if (password !== confirm) {
        setError('两次输入的口令不一致');
        return;
      }
    }
    if (action.kind === 'ban' && reason.trim().length < 4) {
      setError('原因至少 4 个字符');
      return;
    }
    setSubmitting(true);
    try {
      if (action.kind === 'create') {
        await api.createStaff({ username: username.trim(), password, role: 'AUDITOR' });
        await onDone('审计员账号已创建');
      } else if (action.kind === 'ban') {
        await api.banUser(action.user.id, reason.trim());
        await onDone('账号已封禁，会话已踢出');
      } else {
        // 额度校验：必须为有限非负数
        if (!Number.isFinite(limit) || limit < 0) {
          setError('额度不能为负数');
          setSubmitting(false);
          return;
        }
        await api.updateUserQuota(action.user.id, limit);
        await onDone('账户配额已更新');
      }
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={Boolean(action)}
      title={title}
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose}>
            取消
          </button>
          <button
            type="button"
            className={`btn btn-sm ${action.kind === 'ban' ? 'btn-error' : 'btn-primary'}`}
            disabled={submitting}
            onClick={submit}
          >
            {submitting ? <span className="loading loading-spinner loading-xs" /> : null}
            {action.kind === 'create' ? '创建' : action.kind === 'ban' ? '确认封禁' : '保存'}
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        {/* 创建审计员表单：提示初始口令策略与首次登录强制改密 */}
        {action.kind === 'create' ? (
          <>
            <div role="note" className="alert alert-info py-2.5 text-xs">
              <WarningCircle size={16} weight="fill" />
              <span>AUDITOR 首次登录需强制修改口令</span>
            </div>
            <Field label="用户名" htmlFor="staff-username" hint="3–32 位字母、数字、点、下划线或连字符">
              <input
                id="staff-username"
                className="input input-bordered w-full"
                autoComplete="off"
                value={username}
                onChange={(event) => setUsername(event.target.value)}
              />
            </Field>
            <Field label="初始口令" htmlFor="staff-password" hint="至少 10 位，含三类字符">
              <input
                id="staff-password"
                type="password"
                className="input input-bordered w-full"
                autoComplete="new-password"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
              />
            </Field>
            <Field label="确认初始口令" htmlFor="staff-confirm">
              <input
                id="staff-confirm"
                type="password"
                className="input input-bordered w-full"
                autoComplete="new-password"
                value={confirm}
                onChange={(event) => setConfirm(event.target.value)}
              />
            </Field>
          </>
        ) : null}
        {/* 封禁表单：强调封禁的即时副作用（踢出会话、冻结密钥运算），原因写入审计 */}
        {action.kind === 'ban' ? (
          <>
            <div role="alert" className="alert alert-error py-2.5 text-xs">
              <Prohibit size={16} weight="fill" />
              <span>立即踢出全部会话并冻结其密钥运算</span>
            </div>
            <Field label="封禁原因" htmlFor="ban-reason">
              <textarea
                id="ban-reason"
                className="textarea textarea-bordered w-full"
                rows={3}
                placeholder="说明封禁原因（写入审计）"
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              />
            </Field>
          </>
        ) : null}
        {/* 调整额度表单：展示当前已用/上限，输入新的总额度上限 */}
        {action.kind === 'quota' ? (
          <>
            <div className="rounded-xl border border-base-300 bg-base-200/40 p-3 text-xs text-base-content/60">
              已用 {action.user.quotaUsed.toLocaleString()} / 上限 {action.user.quotaLimit.toLocaleString()}
            </div>
            <Field label="用户总额度 limit" htmlFor="user-quota-limit">
              <input
                id="user-quota-limit"
                type="number"
                min={0}
                className="input input-bordered w-full"
                value={limit}
                onChange={(event) => setLimit(Number(event.target.value))}
              />
            </Field>
          </>
        ) : null}
        {error ? (
          <div role="alert" className="alert alert-error py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>{error}</span>
          </div>
        ) : null}
        {/* 对已有用户的操作展示截断后的用户 ID 便于核对 */}
        {action.kind !== 'create' ? (
          <span className="font-mono text-[11px] text-base-content/40">
            用户 ID：{shortHash(action.user.id, 24)}
          </span>
        ) : null}
      </div>
    </Modal>
  );
}
