import axios from 'axios';
import { clearSession, getToken } from '../lib/session';
import { toApiError } from './errors';
import type {
  AclPatchBody,
  AuditEvent,
  Checkpoint,
  CreateKeyBody,
  DecryptResponse,
  EncryptResponse,
  Health,
  KeyVersion,
  KeyView,
  LoginResponse,
  PageResponse,
  SignResponse,
  SystemInfo,
  Usage,
  User,
  VerifyResponse,
  VerifyResult,
} from './types';

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 20_000,
  headers: { Accept: 'application/json' },
});

http.interceptors.request.use((config) => {
  const token = getToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  config.headers['X-Request-Id'] = crypto.randomUUID();
  return config;
});

http.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    const apiError = toApiError(error);
    if (apiError.status === 401 && getToken()) {
      clearSession();
    }
    return Promise.reject(apiError);
  },
);

function authHeader(token: string) {
  return { headers: { Authorization: `Bearer ${token}` } };
}

export const api = {
  async login(username: string, password: string): Promise<LoginResponse> {
    const { data } = await http.post<LoginResponse>('/auth/login', { username, password });
    return data;
  },

  async changePassword(body: { oldPassword: string; newPassword: string }, token?: string): Promise<void> {
    await http.post('/auth/change-password', body, token ? authHeader(token) : undefined);
  },

  async logout(): Promise<void> {
    await http.post('/auth/logout');
  },

  async me(): Promise<User> {
    const { data } = await http.get<User>('/auth/me');
    return data;
  },

  async keys(params?: {
    state?: string;
    type?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<KeyView>> {
    const { data } = await http.get<PageResponse<KeyView>>('/keys', { params });
    return data;
  },

  async key(id: string): Promise<KeyView> {
    const { data } = await http.get<KeyView>(`/keys/${id}`);
    return data;
  },

  async versions(id: string): Promise<KeyVersion[]> {
    const { data } = await http.get<KeyVersion[]>(`/keys/${id}/versions`);
    return data;
  },

  async usage(id: string): Promise<Usage> {
    const { data } = await http.get<Usage>(`/keys/${id}/usage`);
    return data;
  },

  async createKey(body: CreateKeyBody): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>('/keys', body);
    return data.key;
  },

  async rotate(id: string, reason: string): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>(`/keys/${id}/rotate`, { reason });
    return data.key;
  },

  async activate(id: string, version: number, reason: string): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>(`/keys/${id}/versions/${version}/activate`, {
      reason,
    });
    return data.key;
  },

  async revoke(id: string, reason: string): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>(`/keys/${id}/revoke`, { reason });
    return data.key;
  },

  async destroy(id: string, reason: string, confirmName: string): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>(`/keys/${id}/destroy`, {
      reason,
      confirmName,
    });
    return data.key;
  },

  async updateAcl(id: string, body: AclPatchBody): Promise<void> {
    await http.patch(`/keys/${id}/acl`, body);
  },

  async encrypt(body: { keyId: string; plaintext: string; aad?: string }): Promise<EncryptResponse> {
    const { data } = await http.post<EncryptResponse>('/crypto/encrypt', body);
    return data;
  },

  async decrypt(body: { envelope: string; aad?: string }): Promise<DecryptResponse> {
    const { data } = await http.post<DecryptResponse>('/crypto/decrypt', body);
    return data;
  },

  async sign(body: { keyId: string; message: string }): Promise<SignResponse> {
    const { data } = await http.post<SignResponse>('/crypto/sign', body);
    return data;
  },

  async verify(body: { keyId: string; message: string; signature: string }): Promise<VerifyResponse> {
    const { data } = await http.post<VerifyResponse>('/crypto/verify', body);
    return data;
  },

  async auditEvents(params: {
    action?: string;
    outcome?: string;
    phase?: string;
    actorId?: string;
    resourceId?: string;
    fromSeq?: number;
    toSeq?: number;
    page?: number;
    size?: number;
  }): Promise<PageResponse<AuditEvent>> {
    const { data } = await http.get<PageResponse<AuditEvent>>('/audit/events', { params });
    return data;
  },

  async auditVerify(fromSeq: number, toSeq: number): Promise<VerifyResult> {
    const { data } = await http.post<VerifyResult>('/audit/verify', { fromSeq, toSeq });
    return data;
  },

  async checkpoint(): Promise<Checkpoint> {
    const { data } = await http.get<Checkpoint>('/audit/checkpoint');
    return data;
  },

  async users(params?: { page?: number; size?: number }): Promise<PageResponse<User>> {
    const { data } = await http.get<PageResponse<User>>('/admin/users', { params });
    return data;
  },

  async createUser(body: {
    username: string;
    role: 'USER' | 'AUDITOR';
    initialPassword: string;
  }): Promise<User> {
    const { data } = await http.post<{ user: User }>('/admin/users', body);
    return data.user;
  },

  async patchUser(id: string, body: { role?: string; state?: string }): Promise<User> {
    const { data } = await http.patch<{ user: User }>(`/admin/users/${id}`, body);
    return data.user;
  },

  async resetPassword(id: string, newPassword: string): Promise<void> {
    await http.post(`/admin/users/${id}/reset-password`, { newPassword });
  },

  async system(): Promise<SystemInfo> {
    const { data } = await http.get<SystemInfo>('/admin/system');
    return data;
  },

  async health(): Promise<Health> {
    const { data } = await axios.get<Health>('/health', { timeout: 5000 });
    return data;
  },
};
