/**
 * 密码运算接口：加密、解密、签名、验签。
 * 入参/出参中的明文、密文、签名均为 Base64 字符串，超限/校验失败由后端返回 KF-3xxx。
 */

import { http } from './http';
import type { DecryptResponse, EncryptResponse, SignResponse, VerifyResponse } from './types';

export const cryptoApi = {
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
};
