export type Role = 'ADMIN' | 'USER' | 'AUDITOR';

export interface User {
  id: string;
  username: string;
  role: Role;
  state: 'ACTIVE' | 'LOCKED' | 'DISABLED';
  mustChangePassword: boolean;
  createdAt: string;
}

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

export interface KeyView {
  id: string;
  name: string;
  type: 'SYMMETRIC' | 'ASYMMETRIC';
  algorithm: 'SM4-GCM' | 'SM2';
  state: 'ACTIVE' | 'REVOKED' | 'DESTROYED';
  activeVersion: number;
  purposes: string[];
  ownerId: string;
  createdAt: string;
}

export interface CreateKeyBody {
  name: string;
  type: 'SYMMETRIC' | 'ASYMMETRIC';
  algorithm: 'SM4-GCM' | 'SM2';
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

export interface AuditEvent {
  seq: number;
  ts: string;
  action: string;
  actorId: string | null;
  actorRole: string | null;
  resourceType: string | null;
  resourceId: string | null;
  outcome: AuditOutcome;
  errorCode: string | null;
  clientIp: string | null;
  requestId: string | null;
  detail: Record<string, unknown>;
}
