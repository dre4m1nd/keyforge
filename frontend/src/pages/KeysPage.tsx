/**
 * 密钥管理列表页：展示当前用户可见的密钥元数据、状态、所有者（按角色）与窗口用量。
 * 数据来源：['keys', 'all']（api.keys，最多 200 条），仅客户端做搜索/状态/类型过滤与前端分页，
 * 筛选条件变化时重置到第 1 页。创建成功后 invalidate ['keys'] 前缀，使列表与 Dashboard 概览同步刷新。
 * 权限规则：ADMIN/USER 可创建密钥；USER 不显示所有者列；AUDITOR 无创建入口。
 */
import { Eye, Key, LockSimple, MagnifyingGlass, Plus, Warning, WarningCircle } from '@phosphor-icons/react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from '@tanstack/react-router';
import { useMemo, useState } from 'react';
import { api } from '../api';
import { errorText } from '../api/errors';
import type { KeyType, KeyView } from '../api/types';
import { useAuth } from '../auth';
import { Field } from '../components/Field';
import { Modal } from '../components/Modal';
import { PageHeader } from '../components/PageHeader';
import { Pagination } from '../components/Pagination';
import { QuotaBar } from '../components/QuotaBar';
import { StatusBadge } from '../components/StatusBadge';
import { useToast } from '../components/Toast';
import { formatTime, shortHash } from '../lib/format';
import { FROZEN_REASONS, TYPE_LABELS } from '../lib/labels';

export function KeysPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  // 搜索与筛选均为客户端状态；数据源固定拉取一批（size 200）后本地过滤再分页。
  const [search, setSearch] = useState('');
  const [stateFilter, setStateFilter] = useState('ALL');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const [createOpen, setCreateOpen] = useState(false);
  const keysQuery = useQuery({ queryKey: ['keys', 'all'], queryFn: () => api.keys({ size: 200 }) });

  // 按名称/算法/ID 关键字 + 状态 + 类型过滤；仅依赖列表数据与筛选条件，避免无关重算。
  const items = useMemo(() => {
    const term = search.trim().toLowerCase();
    return (keysQuery.data?.items ?? []).filter((key) => {
      const matchSearch =
        !term ||
        key.name.toLowerCase().includes(term) ||
        key.algorithm.toLowerCase().includes(term) ||
        key.id.toLowerCase().includes(term);
      return (
        (stateFilter === 'ALL' || key.state === stateFilter) &&
        (typeFilter === 'ALL' || key.type === typeFilter) &&
        matchSearch
      );
    });
  }, [keysQuery.data, search, stateFilter, typeFilter]);

  if (!user) return null;

  // 权限控制：USER 不显示所有者列；AUDITOR 不可创建。
  const canCreate = user.role === 'ADMIN' || user.role === 'USER';
  const showOwner = user.role !== 'USER';
  const pageSize = 10;
  const paged = items.slice((page - 1) * pageSize, page * pageSize);

  return (
    <>
      {/* 仅 ADMIN/USER 显示创建按钮；AUDITOR 只读查看。 */}
      <PageHeader
        eyebrow="KEYS"
        title="密钥管理"
        description="元数据、版本与配额"
        extra={
          canCreate ? (
            <button
              type="button"
              className="btn btn-primary btn-sm gap-1.5"
              onClick={() => setCreateOpen(true)}
            >
              <Plus size={16} weight="bold" /> 创建密钥
            </button>
          ) : null
        }
      />

      {keysQuery.isError ? (
        <div role="alert" className="alert alert-error mb-4 text-sm">
          <Warning size={18} weight="fill" />
          <span>{errorText(keysQuery.error)}</span>
        </div>
      ) : null}

      <section className="kf-card overflow-hidden">
        <div className="flex flex-wrap items-center gap-2.5 border-b border-base-300 px-4 py-3.5">
          <div className="relative w-full sm:w-72">
            <MagnifyingGlass
              size={15}
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-base-content/40"
            />
            <input
              type="search"
              className="input input-bordered input-sm w-full pl-9"
              placeholder="搜索名称 / 算法 / ID"
              value={search}
              onChange={(event) => {
                setSearch(event.target.value);
                setPage(1);
              }}
            />
          </div>
          <select
            className="select select-bordered select-sm"
            value={stateFilter}
            aria-label="状态筛选"
            onChange={(event) => {
              setStateFilter(event.target.value);
              setPage(1);
            }}
          >
            <option value="ALL">全部状态</option>
            <option value="ACTIVE">ACTIVE</option>
            <option value="REVOKED">REVOKED</option>
            <option value="DESTROYED">DESTROYED</option>
          </select>
          <select
            className="select select-bordered select-sm"
            value={typeFilter}
            aria-label="类型筛选"
            onChange={(event) => {
              setTypeFilter(event.target.value);
              setPage(1);
            }}
          >
            <option value="ALL">全部类型</option>
            <option value="SYMMETRIC">对称 SM4</option>
            <option value="ASYMMETRIC">非对称 SM2</option>
          </select>
          <span className="ml-auto rounded-full border border-base-300 bg-base-200/60 px-2.5 py-1 text-[11px] text-base-content/55">
            {items.length} / {keysQuery.data?.total ?? 0}
          </span>
        </div>

        <div className="overflow-x-auto">
          <table className="table kf-table table-sm">
            <thead>
              <tr>
                <th>名称</th>
                <th>类型 / 算法</th>
                <th>用途</th>
                <th>状态 / 版本</th>
                {showOwner ? <th>所有者</th> : null}
                <th>窗口用量</th>
                <th>创建时间</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {keysQuery.isLoading ? (
                <tr>
                  <td colSpan={showOwner ? 8 : 7} className="py-10 text-center">
                    <span className="loading loading-spinner loading-sm" />
                  </td>
                </tr>
              ) : paged.length === 0 ? (
                <tr>
                  <td colSpan={showOwner ? 8 : 7} className="py-12 text-center">
                    <div className="flex flex-col items-center gap-2 text-base-content/40">
                      <Key size={28} weight="duotone" />
                      <span className="text-sm">
                        {keysQuery.data?.items.length ? '没有匹配的密钥' : '暂无密钥'}
                      </span>
                    </div>
                  </td>
                </tr>
              ) : (
                paged.map((key: KeyView) => (
                  <tr key={key.id} className="hover:bg-base-200/50">
                    <td>
                      <div className="flex flex-col gap-0.5">
                        <div className="flex items-center gap-1.5">
                          <span className="font-semibold">{key.name}</span>
                          {key.frozen ? (
                            <span
                              className="tooltip tooltip-top"
                              data-tip={
                                FROZEN_REASONS[key.frozenReason ?? ''] ?? key.frozenReason ?? '已冻结'
                              }
                            >
                              <span className="badge badge-error badge-sm gap-1">
                                <LockSimple size={11} weight="fill" /> 冻结
                              </span>
                            </span>
                          ) : null}
                        </div>
                        <span className="font-mono text-[11px] text-base-content/45">{key.id}</span>
                      </div>
                    </td>
                    <td>
                      <div className="flex flex-col gap-0.5">
                        <span className="text-[13px]">{TYPE_LABELS[key.type]}</span>
                        <span className="font-mono text-[11px] text-base-content/50">{key.algorithm}</span>
                      </div>
                    </td>
                    <td>
                      <div className="flex flex-wrap gap-1">
                        {key.purposes.map((purpose) => (
                          <span key={purpose} className="badge badge-outline badge-sm font-mono text-[10px]">
                            {purpose}
                          </span>
                        ))}
                      </div>
                    </td>
                    <td>
                      <div className="flex flex-col items-start gap-1">
                        <StatusBadge value={key.state} />
                        <span className="font-mono text-[11px] text-base-content/45">
                          v{key.activeVersion}
                        </span>
                      </div>
                    </td>
                    {showOwner ? (
                      <td>
                        {key.ownerId === user.id ? (
                          <span className="badge badge-info badge-sm">我</span>
                        ) : (
                          <span className="font-mono text-[11px] text-base-content/55">
                            {shortHash(key.ownerId, 12)}
                          </span>
                        )}
                      </td>
                    ) : null}
                    <td className="min-w-44">
                      <QuotaBar used={key.quotaUsed} limit={key.quotaLimit} />
                    </td>
                    <td className="whitespace-nowrap text-[11px] text-base-content/55">
                      {formatTime(key.createdAt)}
                    </td>
                    <td>
                      <span className="tooltip tooltip-left" data-tip="查看详情">
                        <Link
                          to="/keys/$id"
                          params={{ id: key.id }}
                          className="btn btn-circle btn-ghost btn-sm"
                          aria-label={`查看密钥 ${key.name} 详情`}
                        >
                          <Eye size={17} />
                        </Link>
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        <div className="px-4 pb-3.5">
          <Pagination page={page} pageSize={pageSize} total={items.length} onChange={setPage} />
        </div>
      </section>

      {/* 创建成功跳转到密钥详情页继续查看版本与配额。 */}
      <CreateKeyModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={(key) => {
          setCreateOpen(false);
          navigate({ to: '/keys/$id', params: { id: key.id } });
        }}
      />
    </>
  );
}

/**
 * 创建密钥弹窗：服务端生成密钥材料并使用 KEK 包裹，浏览器不接触明文材料。
 * 校验规则：名称必填且 ≤ 64 字符、至少选择一个用途；切换类型时重置为对应默认用途
 * （SYMMETRIC → ENCRYPT/DECRYPT，ASYMMETRIC → SIGN/VERIFY）。
 * 提交成功后 invalidate ['keys'] 刷新所有密钥查询，再由父级 onCreated 跳转到详情页。
 */
function CreateKeyModal({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: (key: KeyView) => void;
}) {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [name, setName] = useState('');
  const [type, setType] = useState<KeyType>('SYMMETRIC');
  const [purposes, setPurposes] = useState<string[]>(['ENCRYPT', 'DECRYPT']);
  // error 同时承载本地校验错误与服务端错误，输入变更时清除旧错误。
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  // 用途选项随类型切换：对称密钥只能加解密，非对称密钥用于签名验签。
  const options = type === 'SYMMETRIC' ? ['ENCRYPT', 'DECRYPT'] : ['SIGN', 'VERIFY'];

  // 表单校验通过后调用 api.createKey；失败时保留输入并展示 errorText(requestError)。
  async function submit(event?: React.FormEvent) {
    event?.preventDefault();
    if (!name.trim()) {
      setError('请输入密钥名称');
      return;
    }
    if (name.trim().length > 64) {
      setError('名称最多 64 个字符');
      return;
    }
    if (purposes.length === 0) {
      setError('至少选择一个用途');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const key = await api.createKey({
        name: name.trim(),
        type,
        algorithm: type === 'SYMMETRIC' ? 'SM4-GCM' : 'SM2',
        purposes,
      });
      toast.success('密钥已创建');
      // 按前缀刷新 ['keys', ...] 所有查询：列表、Dashboard 概览及详情缓存。
      await queryClient.invalidateQueries({ queryKey: ['keys'] });
      setName('');
      setType('SYMMETRIC');
      setPurposes(['ENCRYPT', 'DECRYPT']);
      onCreated(key);
    } catch (requestError) {
      setError(errorText(requestError));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      open={open}
      title="创建密钥"
      onClose={onClose}
      footer={
        <>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose}>
            取消
          </button>
          <button
            type="button"
            className="btn btn-primary btn-sm"
            disabled={submitting}
            onClick={() => submit()}
          >
            {submitting ? <span className="loading loading-spinner loading-xs" /> : <Plus size={15} />}
            创建
          </button>
        </>
      }
    >
      <form className="flex flex-col gap-4" onSubmit={submit}>
        <div role="note" className="alert alert-info py-2.5 text-xs">
          <WarningCircle size={16} weight="fill" />
          <span>材料由服务端生成并由 KEK 包裹，永不下发浏览器</span>
        </div>
        <Field label="密钥名称" htmlFor="key-name">
          <input
            id="key-name"
            className="input input-bordered w-full"
            placeholder="例如 archive-dek"
            value={name}
            onChange={(event) => {
              setName(event.target.value);
              setError(null);
            }}
          />
        </Field>
        <Field label="类型 / 算法" htmlFor="key-type">
          <select
            id="key-type"
            className="select select-bordered w-full"
            value={type}
            onChange={(event) => {
              // 切换类型时同步重置用途，避免把 SIGN/VERIFY 误用于对称密钥。
              const next = event.target.value as KeyType;
              setType(next);
              setPurposes(next === 'SYMMETRIC' ? ['ENCRYPT', 'DECRYPT'] : ['SIGN', 'VERIFY']);
            }}
          >
            <option value="SYMMETRIC">SYMMETRIC · SM4-GCM</option>
            <option value="ASYMMETRIC">ASYMMETRIC · SM2</option>
          </select>
        </Field>
        <Field label="用途">
          <div className="flex flex-wrap gap-4 pt-1">
            {options.map((purpose) => (
              <label key={purpose} className="flex cursor-pointer items-center gap-2 text-sm">
                <input
                  type="checkbox"
                  className="checkbox checkbox-primary checkbox-sm"
                  checked={purposes.includes(purpose)}
                  onChange={(event) => {
                    setPurposes((current) =>
                      event.target.checked
                        ? [...current, purpose]
                        : current.filter((item) => item !== purpose),
                    );
                    setError(null);
                  }}
                />
                <span className="font-mono text-xs">{purpose}</span>
              </label>
            ))}
          </div>
        </Field>
        {error ? (
          <div role="alert" className="alert alert-error py-2.5 text-xs">
            <WarningCircle size={16} weight="fill" />
            <span>{error}</span>
          </div>
        ) : null}
      </form>
    </Modal>
  );
}
