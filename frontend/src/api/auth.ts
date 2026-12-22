/**
 * 认证接口：注册、登录、改密、登出。
 */

import { authHeader, http } from './http';
import type { LoginResponse, User } from './types';

export const authApi = {
  // 自助注册：无需登录，成功后返回新建用户。
  async register(username: string, password: string): Promise<User> {
    const { data } = await http.post<User>('/auth/register', { username, password });
    return data;
  },

  // 登录成功返回 token + user；需强制改密时后端抛 403 KF-1003（带临时 token）。
  async login(username: string, password: string): Promise<LoginResponse> {
    const { data } = await http.post<LoginResponse>('/auth/login', { username, password });
    return data;
  },

  // token 参数用于强制改密流程（此时尚无正式会话）；普通改密走请求拦截器里的会话 token。
  async changePassword(body: { oldPassword: string; newPassword: string }, token?: string): Promise<void> {
    await http.post('/auth/change-password', body, token ? authHeader(token) : undefined);
  },

  async logout(): Promise<void> {
    await http.post('/auth/logout');
  },
};
