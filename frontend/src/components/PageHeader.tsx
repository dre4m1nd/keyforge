/**
 * 页面标题区：小号 eyebrow 标签 + 主标题 + 说明 + 右侧操作区（extra）。
 */

import type { ReactNode } from 'react';

export function PageHeader({
  eyebrow,
  title,
  description,
  extra,
}: {
  eyebrow: string;
  title: string;
  description?: ReactNode;
  extra?: ReactNode;
}) {
  return (
    <div className="mb-5 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
      <div className="min-w-0">
        <p className="mb-1 text-[10px] font-semibold uppercase tracking-[0.16em] text-primary">{eyebrow}</p>
        <h1 className="text-2xl font-semibold tracking-tight text-base-content sm:text-[26px]">{title}</h1>
        {description ? <p className="mt-1 text-sm text-base-content/55">{description}</p> : null}
      </div>
      {extra ? <div className="flex flex-wrap items-center gap-2">{extra}</div> : null}
    </div>
  );
}
