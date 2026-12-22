/**
 * 简单上一页/下一页分页器；总页数 ≤ 1 时不渲染。
 * page 为 1-based 页码，onChange 接收目标页码。
 */

import { CaretLeft, CaretRight } from '@phosphor-icons/react';

export function Pagination({
  page,
  pageSize,
  total,
  onChange,
}: {
  page: number;
  pageSize: number;
  total: number;
  onChange: (page: number) => void;
}) {
  const pageCount = Math.max(1, Math.ceil(total / pageSize));
  if (pageCount <= 1) return null;
  return (
    <div className="mt-3 flex items-center justify-between gap-3 text-xs text-base-content/60">
      <span>
        第 {page} / {pageCount} 页 · 共 {total} 条
      </span>
      <div className="join">
        <button
          type="button"
          className="btn join-item btn-xs"
          disabled={page <= 1}
          onClick={() => onChange(page - 1)}
          aria-label="上一页"
        >
          <CaretLeft size={14} />
        </button>
        <button
          type="button"
          className="btn join-item btn-xs"
          disabled={page >= pageCount}
          onClick={() => onChange(page + 1)}
          aria-label="下一页"
        >
          <CaretRight size={14} />
        </button>
      </div>
    </div>
  );
}
