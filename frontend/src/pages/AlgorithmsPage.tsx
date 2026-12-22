/**
 * 算法策略页（仅 ADMIN 可访问，路由层 RoleGate 已限制）。
 *
 * 职责：展示并切换全系统算法开关（SM4-GCM / SM2）。
 *
 * 数据来源：
 * - 列表：useQuery queryKey ['algorithms']，queryFn 调用 api.algorithms()。
 * - 变更：api.updateAlgorithm(algorithm, { enabled, reason })；原因必填（至少 4 个字符）并写入审计。
 * - 变更成功后 onDone 同时 invalidateQueries(['algorithms']) 与 ['keys']，
 *   让算法策略和依赖其状态的密钥列表一起刷新。
 *
 * 关键规则：停用某算法即全系统停用该算法，所有使用该算法的运算返回 KF-2009，
 * 但管理动作仍允许；启用后相关密钥恢复密码运算。
 * 交互：行内电源/闪电按钮设置 target 打开 AlgorithmModal，nextEnabled 为当前状态取反。
 */
import { ArrowClockwise, Lightning, Power, Sliders, Warning, WarningCircle } from '@phosphor-icons/react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { AlgorithmView } from '../api/types';
import { Field } from '../components/Field';
import { Modal } from '../components/Modal';
import { PageHeader } from '../components/PageHeader';
import { StatusBadge } from '../components/StatusBadge';
import { useToast } from '../components/Toast';
import { formatTime } from '../lib/format';

// 算法标识到中文用途说明的展示映射；未知算法回退显示 '—'
const DESCRIPTIONS: Record<string, string> = {
  'SM4-GCM': '对称分组密码 · 信封加解密',
  SM2: '椭圆曲线签名 · 签名验签',
};

// 算法策略页主组件：加载算法列表，并通过 target 控制启用/停用确认弹窗
export function AlgorithmsPage() {
  const toast = useToast();
  const queryClient = useQueryClient();
  // 当前要切换开关的算法；null 表示弹窗关闭
  const [target, setTarget] = useState<AlgorithmView | null>(null);
  // 全局算法策略列表查询
  const algorithmsQuery = useQuery({ queryKey: ['algorithms'], queryFn: () => api.algorithms() });

  // 策略变更成功后的统一处理：提示、关闭弹窗，并刷新算法与密钥相关查询
  async function onDone(text: string) {
    toast.success(text);
    setTarget(null);
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['algorithms'] }),
      queryClient.invalidateQueries({ queryKey: ['keys'] }),
    ]);
  }

  return (
    <>
      <PageHeader
        eyebrow="ALGORITHM POLICY"
        title="算法策略"
        description="全局开关"
        extra={
          <span className="tooltip tooltip-bottom" data-tip="刷新">
            <button
              type="button"
              className="btn btn-circle btn-ghost btn-sm"
              onClick={() => algorithmsQuery.refetch()}
              aria-label="刷新"
            >
              <ArrowClockwise size={17} />
            </button>
          </span>
        }
      />

      <div role="alert" className="alert alert-warning mb-4 py-2.5 text-xs">
        <Warning size={16} weight="fill" />
        <span>停用后所有使用该算法的运算返回 KF-2009，管理动作仍允许</span>
      </div>

      {algorithmsQuery.isError ? (
        <div role="alert" className="alert alert-error mb-4 text-sm">
          <WarningCircle size={18} weight="fill" />
          <span>{errorText(algorithmsQuery.error)}</span>
        </div>
      ) : null}

      <section className="kf-card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="table kf-table table-sm">
            <thead>
              <tr>
                <th>算法</th>
                <th>状态</th>
                <th>用途</th>
                <th>最近原因</th>
                <th>更新时间</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {algorithmsQuery.isLoading ? (
                <tr>
                  <td colSpan={6} className="py-10 text-center">
                    <span className="loading loading-spinner loading-sm" />
                  </td>
                </tr>
              ) : (algorithmsQuery.data ?? []).length === 0 ? (
                <tr>
                  <td colSpan={6} className="py-12 text-center">
                    <div className="flex flex-col items-center gap-2 text-base-content/40">
                      <Sliders size={28} weight="duotone" />
                      <span className="text-sm">暂无算法策略</span>
                    </div>
                  </td>
                </tr>
              ) : (
                (algorithmsQuery.data ?? []).map((row: AlgorithmView) => (
                  <tr key={row.algorithm} className="hover:bg-base-200/50">
                    <td>
                      <div className="flex items-center gap-2">
                        <span className="grid h-7 w-7 place-items-center rounded-lg bg-primary/10 text-primary">
                          <Sliders size={14} weight="duotone" />
                        </span>
                        <span className="font-mono text-[13px] font-semibold">{row.algorithm}</span>
                      </div>
                    </td>
                    <td>
                      <StatusBadge value={row.enabled ? 'ENABLED' : 'DISABLED'} />
                    </td>
                    <td className="text-xs text-base-content/55">{DESCRIPTIONS[row.algorithm] ?? '—'}</td>
                    <td className="max-w-56 text-xs text-base-content/60">{row.reason || '—'}</td>
                    <td className="whitespace-nowrap text-xs text-base-content/55">
                      {formatTime(row.updatedAt)}
                    </td>
                    <td>
                      {/* 行操作：点击后打开弹窗确认启用/停用该算法 */}
                      <span className="tooltip tooltip-left" data-tip={row.enabled ? '停用' : '启用'}>
                        <button
                          type="button"
                          className={`btn btn-circle btn-ghost btn-sm ${row.enabled ? 'text-error' : 'text-success'}`}
                          aria-label={`${row.enabled ? '停用' : '启用'} ${row.algorithm}`}
                          onClick={() => setTarget(row)}
                        >
                          {row.enabled ? <Power size={17} /> : <Lightning size={17} />}
                        </button>
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>

      <AlgorithmModal target={target} onClose={() => setTarget(null)} onDone={onDone} />
    </>
  );
}

/**
 * 算法开关确认弹窗：展示启用/停用的全局影响，要求填写变更原因后调用 api.updateAlgorithm。
 * 提交时传入 enabled 为目标状态（当前状态取反）以及去除首尾空白的原因文本。
 */
function AlgorithmModal({
  target,
  onClose,
  onDone,
}: {
  target: AlgorithmView | null;
  onClose: () => void;
  onDone: (text: string) => Promise<void>;
}) {
  // 变更原因、错误提示与提交中状态
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  if (!target) return null;
  // 目标状态：切换当前 enabled 的反值（true=启用，false=停用）
  const nextEnabled = !target.enabled;

  // 提交开关变更：原因至少 4 个字符，成功后由 onDone 提示并 invalidateQueries
  async function submit() {
    if (!target) return;
    // 前端先校验必填原因，与后端审计要求保持一致
    if (reason.trim().length < 4) {
      setError('原因至少 4 个字符');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await api.updateAlgorithm(target.algorithm, { enabled: nextEnabled, reason: reason.trim() });
      await onDone(`${target.algorithm} 已${nextEnabled ? '启用' : '停用'}`);
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={Boolean(target)}
      title={`${nextEnabled ? '启用' : '停用'}算法 ${target.algorithm}`}
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose}>
            取消
          </button>
          <button
            type="button"
            className={`btn btn-sm ${nextEnabled ? 'btn-primary' : 'btn-error'}`}
            disabled={submitting}
            onClick={submit}
          >
            {submitting ? <span className="loading loading-spinner loading-xs" /> : null}
            {nextEnabled ? '确认启用' : '确认停用'}
          </button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        <div
          role={nextEnabled ? 'note' : 'alert'}
          className={`alert py-2.5 text-xs ${nextEnabled ? 'alert-info' : 'alert-warning'}`}
        >
          <WarningCircle size={16} weight="fill" />
          <span>
            {nextEnabled
              ? '启用后相关密钥恢复密码运算'
              : '停用后所有使用该算法的运算返回 KF-2009，管理动作仍允许'}
          </span>
        </div>
        <Field label="变更原因" htmlFor="algorithm-reason" error={error}>
          <textarea
            id="algorithm-reason"
            className="textarea textarea-bordered w-full"
            rows={3}
            placeholder="说明变更原因（写入审计）"
            value={reason}
            onChange={(event) => {
              // 输入原因时清除上一次的错误提示
              setReason(event.target.value);
              setError(null);
            }}
          />
        </Field>
      </div>
    </Modal>
  );
}
