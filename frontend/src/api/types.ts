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

export interface AclView {
  principalType: string;
  principalId: string;
  permissions: string[];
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
  acl?: AclView[] | null;
}

export interface KeyVersion {
  version: number;
  state: 'ACTIVE' | 'DEPRECATED' | 'RETIRED' | 'DESTROYED';
  createdAt: string;
  activatedAt: string | null;
  publicDigest: string | null;
}

export interface Usage {
  keyId: string;
  totalLimit: number | null;
  windowLimit: number | null;
  windowSeconds: number | null;
  usedTotal: number;
  usedWindow: number;
  windowStart: string;
}

export interface CreateAclEntry {
  principalType: 'USER';
  principalId: string;
  permissions: string[];
}

export interface CreateKeyBody {
  name: string;
  type: 'SYMMETRIC' | 'ASYMMETRIC';
  algorithm: 'SM4-GCM' | 'SM2';
  purposes: string[];
  quota?: {
    totalOps?: number | null;
    windowOps?: number | null;
    windowSeconds?: number | null;
  };
  acl?: CreateAclEntry[];
}

export interface AclPatchBody {
  grants?: CreateAclEntry[];
  revokes?: Array<{ principalType: 'USER'; principalId: string }>;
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

export type AuditPhase = 'INTENT' | 'RESULT' | 'EVENT';
export type AuditOutcome = 'PENDING' | 'SUCCESS' | 'FAILED' | 'DENIED';

export interface AuditEvent {
  seq: number;
  ts: string;
  phase: AuditPhase;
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
  prevHash: string;
  entryHash: string;
  mac: string;
}

export interface VerifyResult {
  valid: boolean;
  fromSeq: number;
  toSeq: number;
  entriesChecked: number;
  firstInvalidSeq: number | null;
  lastVerifiedSeq: number;
  anchor: { seq: number; hash: string };
  durationMs: number;
}

export interface Checkpoint {
  lastVerifiedSeq: number;
  lastVerifiedHash: string | null;
  updatedAt: string | null;
}

export interface Health {
  status: 'UP' | 'DOWN';
  checks: Record<string, string>;
  version: string;
}

export interface SystemInfo {
  version: string;
  users: { total: number; admins: number; operators: number; auditors: number };
  keys: { total: number };
  audit: Checkpoint;
}
