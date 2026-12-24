/**
 * 算法策略服务接口。
 */
package com.keyforge.service;

import java.util.List;

import com.keyforge.pojo.vo.AlgorithmVO;

public interface AlgorithmPolicyService {

    List<AlgorithmVO> listAlgorithms();

    boolean isEnabled(String algorithm);

    AlgorithmVO updateAlgorithmPolicy(String algorithm, boolean enabled, String reason);
}
