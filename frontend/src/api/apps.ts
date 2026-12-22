/**
 * 应用接入接口：应用管理、访问凭证、密钥授权。
 * 凭证 Secret 仅在创建时返回一次（数据库只存哈希），后续接口只返回 secretHint。
 */

import { http } from './http';
import type { AppCredentialView, AppView, CredentialSecretResponse } from './types';

export const appsApi = {
  async apps(): Promise<AppView[]> {
    const { data } = await http.get<AppView[]>('/apps');
    return data;
  },

  async createApp(body: { name: string; description?: string }): Promise<AppView> {
    const { data } = await http.post<AppView>('/apps', body);
    return data;
  },

  async updateApp(
    id: string,
    body: { name?: string; description?: string | null; state?: 'ACTIVE' | 'SUSPENDED' },
  ): Promise<AppView> {
    const { data } = await http.patch<AppView>(`/apps/${id}`, body);
    return data;
  },

  // 吊销应用（不可恢复），与 PATCH state=SUSPENDED 的停用不同。
  async revokeApp(id: string): Promise<AppView> {
    const { data } = await http.delete<AppView>(`/apps/${id}`);
    return data;
  },

  // 创建凭证成功时才返回一次完整 token，页面须提示用户立即保存。
  async createAppCredential(appId: string, note?: string | null): Promise<CredentialSecretResponse> {
    const { data } = await http.post<CredentialSecretResponse>(`/apps/${appId}/credentials`, {
      note: note?.trim() || null,
    });
    return data;
  },

  async updateAppCredentialNote(
    appId: string,
    credentialId: string,
    note: string | null,
  ): Promise<AppCredentialView> {
    const { data } = await http.patch<AppCredentialView>(`/apps/${appId}/credentials/${credentialId}`, {
      note,
    });
    return data;
  },

  async revokeAppCredential(appId: string, credentialId: string): Promise<AppCredentialView> {
    const { data } = await http.delete<AppCredentialView>(`/apps/${appId}/credentials/${credentialId}`);
    return data;
  },

  // 授权/取消授权：permissions 必须是该密钥 purposes 的子集，由后端校验。
  async putAppGrant(appId: string, keyId: string, permissions: string[]): Promise<AppView> {
    const { data } = await http.put<AppView>(`/apps/${appId}/grants/${keyId}`, { permissions });
    return data;
  },

  async deleteAppGrant(appId: string, keyId: string): Promise<AppView> {
    const { data } = await http.delete<AppView>(`/apps/${appId}/grants/${keyId}`);
    return data;
  },
};
