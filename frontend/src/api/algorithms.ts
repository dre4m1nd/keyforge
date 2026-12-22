/**
 * 算法策略接口：查询算法开关（所有已登录用户）、管理员切换全局开关（仅 ADMIN）。
 */

import { http } from './http';
import type { AlgorithmView } from './types';

export const algorithmsApi = {
  async algorithms(): Promise<AlgorithmView[]> {
    const { data } = await http.get<AlgorithmView[]>('/algorithms');
    return data;
  },

  // 关闭某算法即全系统停用对应密钥运算（管理动作仍允许）；变更需填写原因并记入审计。
  async updateAlgorithm(
    algorithm: string,
    body: { enabled: boolean; reason: string },
  ): Promise<AlgorithmView> {
    const { data } = await http.put<AlgorithmView>(
      `/admin/algorithms/${encodeURIComponent(algorithm)}`,
      body,
    );
    return data;
  },
};
