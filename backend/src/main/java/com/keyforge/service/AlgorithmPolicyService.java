/**
 * 算法策略服务接口。
 */
package com.keyforge.service;

import com.keyforge.pojo.vo.AlgorithmVO;
import java.util.List;

public interface AlgorithmPolicyService {

    List<AlgorithmVO> list();

    boolean isEnabled(String algorithm);

    AlgorithmVO update(String algorithm, boolean enabled, String reason);
}
