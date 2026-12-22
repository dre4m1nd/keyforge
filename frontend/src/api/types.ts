/**
 * 与后端 DTO / Problem 响应对齐的类型定义。
 * 字段命名与 JSON 结构保持一致，避免在页面层重复声明。
 */

// 系统角色：管理员、普通使用者、审计员（只读）。
export type Role = 'ADMIN' | 'USER' | 'AUDITOR';

export type UserState = 'ACTIVE' | 'BANNED' | 'LOCKED' | 'DISABLED';

// 用户视图：quotaUsed / quotaLimit 是用户维度额度；bannedAt / banReason 仅封禁时有值。
export interface User {
  id: string;
  username: string;
  role: Role;
  state: UserState;
  mustChangePassword: boolean;
  quotaLimit: number;
  quotaUsed: number;
  bannedAt: string | null;
  banReason: string | null;
  createdAt: string;
}

/**
 * 后端统一错误体（RFC 7807 风格扩展）。
 * code 对应 KF-xxxx 业务错误码；KF-1003 强制改密时额外带临时 token 与 user。
 */
export interface Problem {
  type: string;
  title: string;
  status: number;
  code: string;
  detail: string;
  requestId: string;
  token?: string;
  user?: User;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

export interface LoginResponse {
  token: string;
  tokenType: string;
  expiresIn: number;
  user: User;
}

export type KeyType = 'SYMMETRIC' | 'ASYMMETRIC';
export type KeyAlgorithm = 'SM4-GCM' | 'SM2';
export type KeyState = 'ACTIVE' | 'REVOKED' | 'DESTROYED';

// 密钥视图：activeVersion 指向当前生效版本；frozen=true 时运算被拒（封禁或算法停用）。
export interface KeyView {
  id: string;
  name: string;
  type: KeyType;
  algorithm: KeyAlgorithm;
  state: KeyState;
  activeVersion: number;
  purposes: string[];
  ownerId: string;
  quotaLimit: number;
  quotaCap: number;
  quotaUsed: number;
  frozen: boolean;
  frozenReason: string | null;
  createdAt: string;
}

export interface KeyVersionView {
  version: number;
  active: boolean;
  hasMaterial: boolean;
  createdAt: string;
}

export interface CreateKeyBody {
  name: string;
  type: KeyType;
  algorithm: KeyAlgorithm;
  purposes: string[];
}

export interface CryptoMeta {
  keyId: string;
  keyVersion: number;
  alg: string;
  plaintextBytes: number;
  envelopeBytes: number;
  requestId: string;
}

export interface EncryptResponse {
  envelope: string;
  meta: CryptoMeta;
}

export interface DecryptResponse {
  plaintext: string;
  meta: CryptoMeta;
}

export interface SignMeta {
  alg: string;
  keyId: string;
  keyVersion: number;
  messageDigest: string;
  userId: string;
}

export interface SignResponse {
  signature: string;
  meta: SignMeta;
}

export interface VerifyResponse {
  valid: boolean;
  meta: SignMeta;
}

export type AuditOutcome = 'SUCCESS' | 'FAILED' | 'DENIED';

// 审计事件：seq 为全局递增序号；adminOverride 标记管理员代操作。
export interface AuditEvent {
  seq: number;
  ts: string;
  severity: string;
  action: string;
  actorId: string | null;
  actorRole: string | null;
  ownerId: string | null;
  resourceType: string | null;
  resourceId: string | null;
  outcome: AuditOutcome;
  errorCode: string | null;
  adminOverride: boolean;
  clientIp: string | null;
  requestId: string | null;
  detail: Record<string, unknown>;
}

export interface AlgorithmView {
  algorithm: string;
  enabled: boolean;
  reason: string | null;
  updatedAt: string | null;
}

export type AppState = 'ACTIVE' | 'SUSPENDED' | 'REVOKED';
export type CredentialState = 'ACTIVE' | 'REVOKED';

export interface AppGrantView {
  keyId: string;
  keyName: string;
  algorithm: KeyAlgorithm;
  permissions: string[];
  createdAt: string;
}

export interface AppCredentialView {
  id: string;
  accessKeyId: string;
  secretHint: string;
  state: CredentialState;
  note: string | null;
  lastUsedAt: string | null;
  createdAt: string;
  revokedAt: string | null;
}

// 应用视图：grants 为已授权密钥列表，credentials 为访问凭证（均不含 Secret 明文）。
export interface AppView {
  id: string;
  ownerId: string;
  ownerUsername: string | null;
  name: string;
  description: string | null;
  state: AppState;
  grants: AppGrantView[];
  credentials: AppCredentialView[];
  createdAt: string;
  updatedAt: string;
}

// 创建凭证的唯一响应：token 只在此时返回，后续接口只给 secretHint。
export interface CredentialSecretResponse {
  credential: AppCredentialView;
  token: string;
}
