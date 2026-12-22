/**
 * axios 实例与全局拦截器（所有业务域 API 模块共用）。
 * - 统一 baseURL `/api/v1`，开发环境由 Vite 代理到 :8080；
 * - 请求自动附加会话 Bearer token（若已登录）与 X-Request-Id；
 * - 响应错误统一转为 ApiError；401 且本地有 token 时清空本地会话。
 */

import axios from 'axios';
import { clearSession, getToken } from '../lib/session';
import { toApiError } from './errors';

// 20 秒超时，避免慢请求长期悬挂；Accept 固定为 JSON。
export const http = axios.create({
  baseURL: '/api/v1',
  timeout: 20_000,
  headers: { Accept: 'application/json' },
});

// 每次请求注入会话令牌和随机请求号，便于与后端日志/审计关联。
http.interceptors.request.use((config) => {
  const token = getToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  config.headers['X-Request-Id'] = crypto.randomUUID();
  return config;
});

// 401 且本地存在 token：说明会话已失效（如后端重启），清掉本地登录态。
// 页面跳转由路由守卫/AuthProvider 的状态变化驱动。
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

// 强制改密时尚未建立正式会话，需要显式带上后端返回的临时 token。
export function authHeader(token: string) {
  return { headers: { Authorization: `Bearer ${token}` } };
}
