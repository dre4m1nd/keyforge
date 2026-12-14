import { Tag } from 'antd';

const TONES: Record<string, string> = {
  ACTIVE: 'success',
  PENDING: 'processing',
  SUCCESS: 'success',
  DEPRECATED: 'warning',
  REVOKED: 'error',
  RETIRED: 'default',
  DESTROYED: 'default',
  FAILED: 'error',
  DENIED: 'warning',
  LOCKED: 'error',
  DISABLED: 'default',
  INTENT: 'processing',
  RESULT: 'default',
  EVENT: 'default',
  ADMIN: 'blue',
  USER: 'geekblue',
  AUDITOR: 'purple',
};

export function StateTag({ value }: { value: string | null | undefined }) {
  const text = value ?? '—';
  return (
    <Tag color={TONES[text] ?? 'default'} className="kf-tag">
      {text}
    </Tag>
  );
}

export function RoleTag({ role }: { role: string }) {
  return (
    <Tag color={TONES[role] ?? 'default'} className="kf-tag">
      {role}
    </Tag>
  );
}
