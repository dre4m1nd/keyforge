/**
 * 状态徽章：把后端枚举（KeyState / UserState / AppState / AuditOutcome / L1-L4 等）
 * 映射为 DaisyUI badge 颜色与图标。未知值回退为灰色 ghost 样式。
 */

import {
  CheckCircle,
  Clock,
  Crown,
  MinusCircle,
  Prohibit,
  ShieldCheck,
  User,
  XCircle,
} from '@phosphor-icons/react';
import type { ReactNode } from 'react';

// 状态值 → badge 颜色类。
const TONE: Record<string, string> = {
  ACTIVE: 'badge-success',
  ENABLED: 'badge-success',
  SUCCESS: 'badge-success',
  PENDING: 'badge-warning',
  DEPRECATED: 'badge-warning',
  INTENT: 'badge-warning',
  SUSPENDED: 'badge-warning',
  L2: 'badge-info',
  L3: 'badge-warning',
  REVOKED: 'badge-error',
  BANNED: 'badge-error',
  FAILED: 'badge-error',
  DENIED: 'badge-error',
  LOCKED: 'badge-error',
  L4: 'badge-error',
  RETIRED: 'badge-ghost',
  DESTROYED: 'badge-ghost',
  DISABLED: 'badge-ghost',
  L1: 'badge-ghost',
};

// 状态值 → 图标；没有映射的状态只显示文字。
const ICON: Record<string, ReactNode> = {
  ACTIVE: <CheckCircle weight="fill" />,
  ENABLED: <CheckCircle weight="fill" />,
  SUCCESS: <CheckCircle weight="fill" />,
  PENDING: <Clock weight="fill" />,
  DEPRECATED: <Clock weight="fill" />,
  INTENT: <Clock weight="fill" />,
  SUSPENDED: <Clock weight="fill" />,
  REVOKED: <Prohibit weight="fill" />,
  BANNED: <Prohibit weight="fill" />,
  FAILED: <XCircle weight="fill" />,
  DENIED: <XCircle weight="fill" />,
  LOCKED: <XCircle weight="fill" />,
  RETIRED: <MinusCircle weight="fill" />,
  DESTROYED: <MinusCircle weight="fill" />,
  DISABLED: <MinusCircle weight="fill" />,
};

export function StatusBadge({ value }: { value: string | null | undefined }) {
  const text = value ?? '—';
  return (
    <span className={`badge badge-sm gap-1.5 whitespace-nowrap font-medium ${TONE[text] ?? 'badge-ghost'}`}>
      {ICON[text] ? <span className="text-[12px]">{ICON[text]}</span> : null}
      {text}
    </span>
  );
}

// 角色徽章配色与图标：管理员皇冠、普通用户人像、审计员盾牌。
const ROLE_TONE: Record<string, string> = {
  ADMIN: 'badge-primary',
  USER: 'badge-info',
  AUDITOR: 'badge-secondary',
};

const ROLE_ICON: Record<string, ReactNode> = {
  ADMIN: <Crown weight="fill" />,
  USER: <User weight="fill" />,
  AUDITOR: <ShieldCheck weight="fill" />,
};

export function RoleBadge({ role, label }: { role: string; label?: string }) {
  return (
    <span
      className={`badge badge-sm gap-1.5 whitespace-nowrap font-medium ${ROLE_TONE[role] ?? 'badge-ghost'}`}
    >
      {ROLE_ICON[role] ? <span className="text-[12px]">{ROLE_ICON[role]}</span> : null}
      {label ?? role}
    </span>
  );
}
