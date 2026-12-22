/**
 * 表单字段包装：label + 控件 + 错误/提示文案。
 * 有 error 时优先展示错误（role=alert），否则展示 hint。
 */

import type { ReactNode } from 'react';

export function Field({
  label,
  htmlFor,
  error,
  hint,
  children,
}: {
  label: ReactNode;
  htmlFor?: string;
  error?: string | null;
  hint?: ReactNode;
  children: ReactNode;
}) {
  return (
    <div className="flex flex-col gap-1.5">
      <label className="text-xs font-semibold text-base-content/75" htmlFor={htmlFor}>
        {label}
      </label>
      {children}
      {error ? (
        <span className="text-xs text-error" role="alert">
          {error}
        </span>
      ) : hint ? (
        <span className="text-xs text-base-content/50">{hint}</span>
      ) : null}
    </div>
  );
}
