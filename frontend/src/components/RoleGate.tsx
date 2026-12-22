/**
 * 页面级角色守卫：当前用户角色不在 allow 列表时渲染 403 提示页。
 * 仅用于改善体验，真正的权限校验在后端。
 */

import { Prohibit } from '@phosphor-icons/react';
import type { ReactNode } from 'react';
import type { Role } from '../api/types';
import { useAuth } from '../auth';

export function RoleGate({ allow, children }: { allow: Role[]; children: ReactNode }) {
  const { user } = useAuth();
  if (!user) return null;
  if (!allow.includes(user.role)) {
    return (
      <div className="flex min-h-[50vh] flex-col items-center justify-center gap-3 text-center">
        <span className="grid h-14 w-14 place-items-center rounded-2xl bg-error/10 text-error">
          <Prohibit size={28} weight="duotone" />
        </span>
        <h2 className="text-xl font-semibold">403 · 无权访问</h2>
        <p className="text-sm text-base-content/60">当前角色 {user.role} 无权访问此页面。</p>
      </div>
    );
  }
  return children;
}
