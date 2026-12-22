/**
 * 密钥管理接口：列表、版本、创建及生命周期操作（轮换/回滚/吊销/销毁）、额度调整。
 * 密钥写操作响应由后端包在 { key } 中，这里统一解包返回 KeyView。
 */

import { http } from './http';
import type { CreateKeyBody, KeyVersionView, KeyView, PageResponse } from './types';

export const keysApi = {
  // 密钥分页列表；USER 只能看到自己的，ADMIN/AUDITOR 可见范围由后端决定。
  async keys(params?: {
    state?: string;
    type?: string;
    ownerId?: string;
    page?: number;
    size?: number;
  }): Promise<PageResponse<KeyView>> {
    const { data } = await http.get<PageResponse<KeyView>>('/keys', { params });
    return data;
  },

  // 查看指定密钥的版本列表（属主 / ADMIN / AUDITOR 可读）。
  async keyVersions(id: string): Promise<KeyVersionView[]> {
    const { data } = await http.get<KeyVersionView[]>(`/keys/${id}/versions`);
    return data;
  },

  async createKey(body: CreateKeyBody): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>('/keys', body);
    return data.key;
  },

  // 生命周期操作：轮换生成新版本、回滚到旧版本、吊销、销毁（均需 reason 或确认名）。
  async rotate(id: string): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>(`/keys/${id}/rotate`);
    return data.key;
  },

  async rollback(id: string, version: number, reason: string): Promise<KeyView> {
    const { data } = await http.post<{ key: KeyView }>(`/keys/${id}/rollback`, { version, reason });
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

  // 额度调整：属主只能改 limit（≤ cap），ADMIN 可同时改 cap。
  async updateKeyQuota(id: string, body: { limit?: number; cap?: number }): Promise<KeyView> {
    const { data } = await http.patch<{ key: KeyView }>(`/keys/${id}/quota`, body);
    return data.key;
  },
};
