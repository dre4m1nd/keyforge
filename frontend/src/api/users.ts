/**
 * 管理员用户管理接口（仅 ADMIN 有权限）：列表、创建审计员、封禁/解封、用户额度调整。
 */

import { http } from './http';
import type { PageResponse, User } from './types';

export const usersApi = {
  async users(params?: {
    role?: string;
    state?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<User>> {
    const { data } = await http.get<PageResponse<User>>('/admin/users', { params });
    return data;
  },

  // 仅能创建审计员；新账号首次登录强制改密。
  async createStaff(body: { username: string; password: string; role: 'AUDITOR' }): Promise<User> {
    const { data } = await http.post<User>('/admin/users', body);
    return data;
  },

  // 封禁会踢下线并冻结名下密钥；原因必填，由页面校验。
  async banUser(id: string, reason: string): Promise<User> {
    const { data } = await http.post<User>(`/admin/users/${id}/ban`, { reason });
    return data;
  },

  async unbanUser(id: string): Promise<User> {
    const { data } = await http.post<User>(`/admin/users/${id}/unban`);
    return data;
  },

  async updateUserQuota(id: string, limit: number): Promise<User> {
    const { data } = await http.patch<User>(`/admin/users/${id}/quota`, { limit });
    return data;
  },
};
