/**
 * 密钥详情页：展示单个密钥的元数据、生命周期状态、版本列表与配额用量，并提供管理动作弹窗。
 * 数据来源：从 ['keys', 'all']（api.keys，若列表未包含该 key 视为不可见/404）派生当前密钥；
 * 版本列表使用 ['keys', id, 'versions']（api.keyVersions），仅在 id 与 key 都存在时启用。
 * 所有管理动作完成后 invalidate ['keys'] 前缀，统一刷新列表、详情派生数据与版本查询。
 * 权限规则：ADMIN 或密钥所有者（USER 且 ownerId === user.id）可管理；ADMIN 管理他人密钥时标记“代操作”。
 * 状态规则：仅 ACTIVE 可轮换/吊销/调整配额/激活旧版本；ACTIVE 或 REVOKED 可销毁；冻结不阻止管理动作但拒绝密码运算。
 */
import {
  ArrowCounterClockwise,
  ArrowLeft,
  ArrowsClockwise,
  CheckCircle,
  Key,
  LockSimple,
  MinusCircle,
  PencilSimple,
  Prohibit,
  Trash,
  Warning,
  WarningCircle,
} from '@phosphor-icons/react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from '@tanstack/react-router';
import { useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { KeyVersionView, KeyView } from '../api/types';
import { useAuth } from '../auth';
import { Field } from '../components/Field';
import { Modal } from '../components/Modal';
import { QuotaBar } from '../components/QuotaBar';
import { StatusBadge } from '../components/StatusBadge';
import { useToast } from '../components/Toast';
import { formatTime, shortHash } from '../lib/format';
import { FROZEN_REASONS, TYPE_LABELS } from '../lib/labels';

// 弹窗动作联合类型：null 表示关闭；rollback 需携带目标版本号用于标题、校验与 API 调用。
type KeyAction =
  | { kind: 'rotate' }
  | { kind: 'rollback'; version: number }
  | { kind: 'revoke' }
  | { kind: 'destroy' }
  | { kind: 'quota' }
  | null;

export function KeyDetailPage() {
  const params = useParams({ strict: false }) as { id?: string };
  const id = params.id;
  const { user } = useAuth();
  // 当前打开的管理动作；关闭为 null，由 KeyActionModal 渲染对应表单。
  const [action, setAction] = useState<KeyAction>(null);
  // 从共享列表缓存中查找当前密钥；缓存刷新（invalidate ['keys']）会自动更新详情数据。
  const keysQuery = useQuery({ queryKey: ['keys', 'all'], queryFn: () => api.keys({ size: 200 }) });
  const key = keysQuery.data?.items.find((item) => item.id === id);
  // 版本查询依赖 key 已存在再发起，避免对不存在/无权限的 id 发送请求。
  const versionsQuery = useQuery({
    queryKey: ['keys', id, 'versions'],
    queryFn: () => api.keyVersions(id ?? ''),
    enabled: Boolean(id && key),
  });

  if (!user) return null;

  if (keysQuery.isLoading) {
    return (
      <div className="kf-card p-6">
        <div className="skeleton mb-4 h-8 w-56" />
        <div className="skeleton mb-2 h-4 w-full" />
        <div className="skeleton mb-2 h-4 w-4/5" />
        <div className="skeleton h-4 w-2/3" />
      </div>
    );
  }

  if (keysQuery.isError) {
    return (
      <div role="alert" className="alert alert-error text-sm">
        <Warning size={18} weight="fill" />
        <span>{errorText(keysQuery.error)}</span>
        <button type="button" className="btn btn-ghost btn-xs" onClick={() => keysQuery.refetch()}>
          重试
        </button>
      </div>
    );
  }

  if (!key) {
    return (
      <div className="kf-card flex flex-col items-center gap-3 p-10 text-center">
        <span className="grid h-14 w-14 place-items-center rounded-2xl bg-base-200 text-base-content/40">
          <Key size={28} weight="duotone" />
        </span>
        <h2 className="text-lg font-semibold">404 · 密钥不存在或不可见</h2>
        <Link to="/keys" className="btn btn-primary btn-sm">
          返回密钥列表
        </Link>
      </div>
    );
  }

  const versions = versionsQuery.data ?? [];
  // 权限与状态派生：AUDITOR 只读；USER 仅能管理自己的密钥；ADMIN 可管理任意密钥。
  const canManage = user.role === 'ADMIN' || (user.role === 'USER' && key.ownerId === user.id);
  const isActive = key.state === 'ACTIVE';
  const isOverride = user.role === 'ADMIN' && key.ownerId !== user.id;

  return (
    <>
      <div className="mb-5 flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
        <div className="min-w-0">
          <Link to="/keys" className="btn btn-ghost btn-xs -ml-2 mb-1 gap-1 text-base-content/55">
            <ArrowLeft size={14} /> 密钥列表
          </Link>
          <p className="mb-1 text-[10px] font-semibold uppercase tracking-[0.16em] text-primary">
            KEY DETAIL
          </p>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-semibold tracking-tight">{key.name}</h1>
            <StatusBadge value={key.state} />
            {key.frozen ? (
              <span className="badge badge-error badge-sm gap-1">
                <LockSimple size={11} weight="fill" /> 冻结
              </span>
            ) : null}
            {isOverride ? <span className="badge badge-warning badge-sm">代操作</span> : null}
          </div>
          <p className="mt-1.5 text-xs text-base-content/50">
            <span className="font-mono">{key.id}</span> · {formatTime(key.createdAt)} · 所有者{' '}
            {key.ownerId === user.id ? user.username : shortHash(key.ownerId, 12)}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {canManage && isActive ? (
            <button
              type="button"
              className="btn btn-ghost btn-sm gap-1.5"
              onClick={() => setAction({ kind: 'rotate' })}
            >
              <ArrowsClockwise size={15} /> 轮换
            </button>
          ) : null}
          {canManage && isActive ? (
            <button
              type="button"
              className="btn btn-ghost btn-sm gap-1.5"
              onClick={() => setAction({ kind: 'quota' })}
            >
              <PencilSimple size={15} /> 配额
            </button>
          ) : null}
          {canManage && isActive ? (
            <button
              type="button"
              className="btn btn-error btn-outline btn-sm gap-1.5"
              onClick={() => setAction({ kind: 'revoke' })}
            >
              <Prohibit size={15} /> 吊销
            </button>
          ) : null}
          {canManage && (isActive || key.state === 'REVOKED') ? (
            <button
              type="button"
              className="btn btn-error btn-sm gap-1.5"
              onClick={() => setAction({ kind: 'destroy' })}
            >
              <Trash size={15} /> 销毁
            </button>
          ) : null}
        </div>
      </div>

      {/* 状态提示区：冻结/吊销/销毁各自说明当前可用能力与限制。 */}
      {key.frozen ? (
        <div role="alert" className="alert alert-error mb-4 text-sm">
          <LockSimple size={18} weight="fill" />
          <div>
            <div className="font-medium">
              密钥已冻结：{FROZEN_REASONS[key.frozenReason ?? ''] ?? key.frozenReason ?? '未知原因'}
            </div>
            <div className="text-xs opacity-80">密码运算被拒绝，管理动作仍允许</div>
          </div>
        </div>
      ) : null}
      {key.state === 'REVOKED' ? (
        <div role="alert" className="alert alert-warning mb-4 text-sm">
          <Prohibit size={18} weight="fill" />
          <span>密钥已吊销：运算被拒绝，仅可销毁清除材料</span>
        </div>
      ) : null}
      {key.state === 'DESTROYED' ? (
        <div role="alert" className="alert alert-info mb-4 text-sm">
          <Trash size={18} weight="fill" />
          <span>密钥已销毁：版本材料已清除</span>
        </div>
      ) : null}

      <section className="kf-card mb-4 grid gap-x-6 gap-y-4 p-4 sm:grid-cols-2 xl:grid-cols-3">
        <MetaItem label="类型 / 算法" value={`${TYPE_LABELS[key.type]} · ${key.algorithm}`} />
        <div>
          <dt className="mb-1 text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
            用途
          </dt>
          <div className="flex flex-wrap gap-1">
            {key.purposes.map((purpose) => (
              <span key={purpose} className="badge badge-outline badge-sm font-mono text-[10px]">
                {purpose}
              </span>
            ))}
          </div>
        </div>
        <MetaItem label="主版本" value={`v${key.activeVersion} · 共 ${versions.length || '—'} 个版本`} />
        <MetaItem
          label="窗口用量"
          value={`${key.quotaUsed.toLocaleString()} / ${key.quotaLimit.toLocaleString()}`}
        />
        <MetaItem label="配额上限" value={key.quotaCap.toLocaleString()} />
        <div>
          <dt className="mb-1 text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
            生命周期
          </dt>
          <StatusBadge value={key.state} />
        </div>
      </section>

      <div className="grid gap-3.5 xl:grid-cols-[1.5fr_1fr]">
        <section className="kf-card overflow-hidden">
          <div className="flex items-center justify-between border-b border-base-300 px-4 py-3.5">
            <h2 className="text-[15px] font-semibold">密钥版本</h2>
            <span className="text-[11px] text-base-content/45">DEPRECATED 仅用于历史解密</span>
          </div>
          {versionsQuery.isError ? (
            <div className="alert alert-error m-4 text-sm">
              <Warning size={18} weight="fill" />
              <span>{errorText(versionsQuery.error)}</span>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="table kf-table table-sm">
                <thead>
                  <tr>
                    <th>版本</th>
                    <th>状态</th>
                    <th>材料</th>
                    <th>创建时间</th>
                    <th />
                  </tr>
                </thead>
                <tbody>
                  {versionsQuery.isLoading ? (
                    <tr>
                      <td colSpan={5} className="py-8 text-center">
                        <span className="loading loading-spinner loading-sm" />
                      </td>
                    </tr>
                  ) : versions.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="py-8 text-center text-sm text-base-content/45">
                        暂无版本记录
                      </td>
                    </tr>
                  ) : (
                    versions.map((row: KeyVersionView) => (
                      <tr key={row.version}>
                        <td className="font-mono text-xs">v{row.version}</td>
                        <td>
                          <StatusBadge
                            value={row.active ? 'ACTIVE' : row.hasMaterial ? 'DEPRECATED' : 'RETIRED'}
                          />
                        </td>
                        <td className="text-xs">
                          <span className="inline-flex items-center gap-1 text-base-content/60">
                            {row.hasMaterial ? (
                              <CheckCircle size={14} weight="fill" className="text-success" />
                            ) : (
                              <MinusCircle size={14} weight="fill" className="text-base-content/35" />
                            )}
                            {row.hasMaterial ? '已包裹' : '已清除'}
                          </span>
                        </td>
                        <td className="whitespace-nowrap text-xs text-base-content/55">
                          {formatTime(row.createdAt)}
                        </td>
                        <td>
                          {/* 仅有效状态、非当前主版本且材料仍在的版本可被重新激活（回滚）。 */}
                          {canManage && isActive && !row.active && row.hasMaterial ? (
                            <span className="tooltip tooltip-left" data-tip="激活此版本">
                              <button
                                type="button"
                                className="btn btn-circle btn-ghost btn-sm"
                                aria-label={`激活版本 v${row.version}`}
                                onClick={() => setAction({ kind: 'rollback', version: row.version })}
                              >
                                <ArrowCounterClockwise size={16} />
                              </button>
                            </span>
                          ) : null}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="kf-card p-4">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="text-[15px] font-semibold">配额与用量</h2>
            {canManage ? (
              <button
                type="button"
                className="btn btn-ghost btn-xs gap-1 text-primary"
                onClick={() => setAction({ kind: 'quota' })}
              >
                <PencilSimple size={13} /> 调整
              </button>
            ) : null}
          </div>
          <div className="flex flex-col gap-4">
            <QuotaBar used={key.quotaUsed} limit={key.quotaLimit} cap={key.quotaCap} />
            <dl className="grid grid-cols-2 gap-3 text-sm">
              <div>
                <dt className="text-[11px] text-base-content/45">当前配额</dt>
                <dd className="font-semibold">{key.quotaLimit.toLocaleString()}</dd>
              </div>
              <div>
                <dt className="text-[11px] text-base-content/45">上限 cap</dt>
                <dd className="font-semibold">{key.quotaCap.toLocaleString()}</dd>
              </div>
            </dl>
            <p className="text-xs leading-relaxed text-base-content/45">
              {user.role === 'ADMIN' ? '管理员可调整 limit 与 cap' : '使用者只能在 cap 内调整 limit'}
            </p>
          </div>
        </section>
      </div>

      {/* 以动作类型+版本作 key，切换动作时重新挂载弹窗以重置表单/校验状态。 */}
      <KeyActionModal
        key={action ? `${action.kind}-${action.kind === 'rollback' ? action.version : ''}` : 'none'}
        action={action}
        keyView={key}
        canChangeCap={user.role === 'ADMIN'}
        onClose={() => setAction(null)}
      />
    </>
  );
}

// 详情页元数据条目：统一 dt/dd 样式。
function MetaItem({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="mb-1 text-[10px] font-semibold uppercase tracking-wider text-base-content/40">
        {label}
      </dt>
      <dd className="text-sm font-medium">{value}</dd>
    </div>
  );
}

/**
 * 密钥管理动作弹窗：处理轮换、回滚/激活旧版本、吊销、销毁与配额调整。
 * 校验规则：回滚/吊销/销毁需 4~200 字符理由（写入审计）；销毁必须输入与密钥名称完全一致的
 * confirmName 做二次确认；配额 limit/cap 不得为负，且管理员设置的 cap 不得小于 limit。
 * 权限：canChangeCap 仅 ADMIN 为 true，普通使用者只能调整 limit 并沿用原 cap 上限。
 * 错误：本地校验与服务端异常都显示在弹窗内 error 区域，失败时保留表单供修正。
 * 成功后 invalidate ['keys'] 前缀刷新密钥与版本数据，再关闭弹窗并提示 toast。
 */
function KeyActionModal({
  action,
  keyView,
  canChangeCap,
  onClose,
}: {
  action: KeyAction;
  keyView: KeyView;
  canChangeCap: boolean;
  onClose: () => void;
}) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [reason, setReason] = useState('');
  // confirmName：销毁动作的二次确认输入，服务端也会校验该名称。
  const [confirmName, setConfirmName] = useState('');
  // limit/cap 以打开弹窗时的当前配额初始化；cap 仅管理员可修改。
  const [limit, setLimit] = useState(keyView.quotaLimit);
  const [cap, setCap] = useState(keyView.quotaCap);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  if (!action) return null;

  const title =
    action.kind === 'rotate'
      ? '轮换密钥'
      : action.kind === 'rollback'
        ? `激活旧版本 v${action.version}`
        : action.kind === 'revoke'
          ? '吊销密钥'
          : action.kind === 'destroy'
            ? '销毁密钥'
            : '调整配额';

  // 吊销与销毁使用危险样式按钮，其余动作使用主按钮。
  const danger = action.kind === 'revoke' || action.kind === 'destroy';

  // 统一提交入口：先执行本地校验，再按 action.kind 分派到对应 api 方法。
  async function submit() {
    if (!action) return;
    setError(null);
    // 审计类动作必须填写理由；销毁额外要求确认名称一致。
    if (action.kind === 'rollback' || action.kind === 'revoke' || action.kind === 'destroy') {
      if (reason.trim().length < 4) {
        setError('理由至少 4 个字符');
        return;
      }
      if (reason.length > 200) {
        setError('理由最多 200 个字符');
        return;
      }
    }
    if (action.kind === 'destroy' && confirmName.trim() !== keyView.name) {
      setError('输入的密钥名称不一致');
      return;
    }
    // 配额规则：仅 ADMIN 提交 cap；cap 必须 ≥ limit，避免出现上限低于当前配额。
    if (action.kind === 'quota') {
      if (!Number.isFinite(limit) || limit < 0) {
        setError('配额不能为负数');
        return;
      }
      if (canChangeCap && (!Number.isFinite(cap) || cap < 0)) {
        setError('上限不能为负数');
        return;
      }
      if (canChangeCap && cap < limit) {
        setError('上限不能小于当前配额');
        return;
      }
    }
    setSubmitting(true);
    try {
      if (action.kind === 'rotate') {
        await api.rotate(keyView.id);
        toast.success('密钥已轮换，新版本已生效');
      } else if (action.kind === 'rollback') {
        await api.rollback(keyView.id, action.version, reason.trim());
        toast.success(`主版本已切换为 v${action.version}`);
      } else if (action.kind === 'revoke') {
        await api.revoke(keyView.id, reason.trim());
        toast.success('密钥已吊销');
      } else if (action.kind === 'destroy') {
        await api.destroy(keyView.id, reason.trim(), confirmName.trim());
        toast.success('密钥已销毁');
      } else {
        await api.updateKeyQuota(keyView.id, {
          limit,
          ...(canChangeCap ? { cap } : {}),
        });
        toast.success('配额已更新');
      }
      // 刷新 ['keys', ...] 所有查询：密钥列表、当前详情与 ['keys', id, 'versions'] 版本表。
      await queryClient.invalidateQueries({ queryKey: ['keys'] });
      onClose();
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
            className={`btn btn-sm ${danger ? 'btn-error' : 'btn-primary'}`}
            disabled={submitting}
            onClick={submit}
          >
            {submitting ? <span className="loading loading-spinner loading-xs" /> : null}
            {action.kind === 'rotate'
              ? '确认轮换'
              : action.kind === 'rollback'
                ? '确认激活'
                : action.kind === 'revoke'
                  ? '确认吊销'
                  : action.kind === 'destroy'
                    ? '确认销毁'
                    : '保存配额'}
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        {/* 轮换：主版本递增并生效，旧版本保留为 DEPRECATED。 */}
        {action.kind === 'rotate' ? (
          <div role="note" className="alert alert-info py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>
              主版本 v{keyView.activeVersion} → v{keyView.activeVersion + 1}；旧版本保留为 DEPRECATED
            </span>
          </div>
        ) : null}
        {/* 回滚会重新启用旧版本材料，提示风险并要求填写审计理由。 */}
        {action.kind === 'rollback' ? (
          <>
            <div role="alert" className="alert alert-warning py-2.5 text-xs">
              <Warning size={16} weight="fill" />
              <span>回滚会重新暴露旧版本 v{action.version}</span>
            </div>
            <Field label="理由" htmlFor="rollback-reason">
              <textarea
                id="rollback-reason"
                className="textarea textarea-bordered w-full"
                rows={3}
                placeholder="说明回滚原因（写入审计）"
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              />
            </Field>
          </>
        ) : null}
        {/* 吊销不可恢复，之后所有密码运算被拒绝。 */}
        {action.kind === 'revoke' ? (
          <>
            <div role="alert" className="alert alert-warning py-2.5 text-xs">
              <Warning size={16} weight="fill" />
              <span>吊销后所有密码运算立即拒绝，且不可恢复</span>
            </div>
            <Field label="理由" htmlFor="revoke-reason">
              <textarea
                id="revoke-reason"
                className="textarea textarea-bordered w-full"
                rows={3}
                placeholder="说明吊销原因（写入审计）"
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              />
            </Field>
          </>
        ) : null}
        {/* 销毁不可逆：清除材料并要求输入密钥名称二次确认。 */}
        {action.kind === 'destroy' ? (
          <>
            <div role="alert" className="alert alert-error py-2.5 text-xs">
              <Trash size={16} weight="fill" />
              <span>销毁不可逆：密钥材料被清除，历史信封无法解密</span>
            </div>
            <Field label="理由" htmlFor="destroy-reason">
              <textarea
                id="destroy-reason"
                className="textarea textarea-bordered w-full"
                rows={3}
                placeholder="说明销毁原因（写入审计）"
                value={reason}
                onChange={(event) => setReason(event.target.value)}
              />
            </Field>
            <Field label={`输入密钥名称确认：${keyView.name}`} htmlFor="destroy-confirm">
              <input
                id="destroy-confirm"
                className="input input-bordered w-full"
                autoComplete="off"
                placeholder={keyView.name}
                value={confirmName}
                onChange={(event) => setConfirmName(event.target.value)}
              />
            </Field>
          </>
        ) : null}
        {/* 配额调整：管理员可同时改 limit/cap，普通使用者只能改 limit。 */}
        {action.kind === 'quota' ? (
          <>
            <div role="note" className="alert alert-info py-2.5 text-xs">
              <WarningCircle size={16} weight="fill" />
              <span>{canChangeCap ? '管理员可同时调整 limit 与 cap' : '使用者只能调整 limit'}</span>
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="密钥配额 limit" htmlFor="quota-limit">
                <input
                  id="quota-limit"
                  type="number"
                  min={0}
                  className="input input-bordered w-full"
                  value={limit}
                  onChange={(event) => setLimit(Number(event.target.value))}
                />
              </Field>
              <Field label="管理员上限 cap" htmlFor="quota-cap">
                <input
                  id="quota-cap"
                  type="number"
                  min={0}
                  className="input input-bordered w-full"
                  disabled={!canChangeCap}
                  value={cap}
                  onChange={(event) => setCap(Number(event.target.value))}
                />
              </Field>
            </div>
          </>
        ) : null}
        {error ? (
          <div role="alert" className="alert alert-error py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>{error}</span>
          </div>
        ) : null}
      </div>
    </Modal>
  );
}
