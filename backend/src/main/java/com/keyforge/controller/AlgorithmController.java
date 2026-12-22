/**
 * 算法策略接口：查询算法开关，管理员可更新启用状态与原因。
 */
package com.keyforge.controller;

import com.keyforge.pojo.vo.AlgorithmVO;
import com.keyforge.service.AlgorithmPolicyService;
import com.keyforge.pojo.request.UpdateAlgorithmRequest;
import cn.dev33.satoken.annotation.SaCheckRole;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AlgorithmController {

    private final AlgorithmPolicyService service;

    public AlgorithmController(AlgorithmPolicyService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/algorithms", "/algorithms"})
    public List<AlgorithmVO> list() {
        return service.list();
    }

    @PutMapping({"/api/v1/admin/algorithms/{algorithm}", "/admin/algorithms/{algorithm}"})
    @SaCheckRole("ADMIN")
    public AlgorithmVO update(@PathVariable String algorithm,
                                @Valid @RequestBody UpdateAlgorithmRequest request) {
        return service.update(algorithm, request.enabled(), request.reason());
    }
}
