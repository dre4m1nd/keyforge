/**
 * 枚举展示文案与筛选项常量：密钥类型、冻结原因、角色、审计动作/结果/级别。
 * 与后端枚举值一一对应，修改后端枚举时需同步更新。
 */

import type { KeyType } from '../api/types';

export const TYPE_LABELS: Record<KeyType, string> = {
  SYMMETRIC: '对称',
  ASYMMETRIC: '非对称',
};

export const FROZEN_REASONS: Record<string, string> = {
  OWNER_BANNED: '所属账户被封禁',
  ALGORITHM_DISABLED: '算法已被管理员停用',
};

export const ROLE_LABELS: Record<string, string> = {
  ADMIN: '管理员',
  USER: '使用者',
  AUDITOR: '审计员',
};

export const AUDIT_ACTIONS = [
  'LOGIN_SUCCESS',
  'LOGIN_FAILED',
  'LOGOUT',
  'USER_REGISTER',
  'PASSWORD_CHANGE',
  'PASSWORD_CHANGE_FAILED',
  'ACCOUNT_CREATE',
  'ACCOUNT_BAN',
  'ACCOUNT_UNBAN',
  'USER_QUOTA_UPDATE',
  'ALGORITHM_POLICY',
  'KEY_CREATE',
  'KEY_ROTATE',
  'KEY_ROLLBACK',
  'KEY_REVOKE',
  'KEY_DESTROY',
  'KEY_QUOTA_UPDATE',
  'APP_CREATE',
  'APP_UPDATE',
  'APP_REVOKE',
  'APP_CREDENTIAL_CREATE',
  'APP_CREDENTIAL_UPDATE',
  'APP_CREDENTIAL_REVOKE',
  'APP_GRANT',
  'APP_GRANT_REVOKE',
  'CRYPTO_ENCRYPT',
  'CRYPTO_DECRYPT',
  'CRYPTO_SIGN',
  'CRYPTO_VERIFY',
  'AUDIT_QUERY',
];

export const AUDIT_OUTCOMES = ['SUCCESS', 'FAILED', 'DENIED'];
export const AUDIT_SEVERITIES = ['L1', 'L2', 'L3', 'L4'];
