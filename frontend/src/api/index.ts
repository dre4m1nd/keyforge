import axios from 'axios';
import { clearSession, getToken } from '../lib/session';
import { toApiError } from './errors';
import type {
  AuditEvent,
  CreateKeyBody,
  DecryptResponse,
  EncryptResponse,
  KeyView,
  LoginResponse,
  PageResponse,
  SignResponse,
  VerifyResponse,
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

  async keys(params?: {
    state?: string;
    type?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<KeyView>> {
    const { data } = await http.get<PageResponse<KeyView>>('/keys', { params });
    return data;
  },

  async createKey(body: CreateKeyBody): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>('/keys', body);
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
};
