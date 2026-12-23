/**
 * 密钥管理接口：创建、列表、版本、轮换、回滚、吊销、销毁与额度调整。
 */
package com.keyforge.controller;

import com.keyforge.common.PageResponse;
import com.keyforge.service.KeyLifecycleService;
import com.keyforge.pojo.request.CreateKeyRequest;
import com.keyforge.pojo.request.DestroyRequest;
import com.keyforge.pojo.request.KeyQuotaRequest;
import com.keyforge.pojo.response.KeyResponse;
import com.keyforge.pojo.vo.KeyVersionVO;
import com.keyforge.pojo.vo.KeyVO;
import com.keyforge.pojo.request.ReasonRequest;
import com.keyforge.pojo.request.RollbackRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/keys")
public class KeyController {

    private final KeyLifecycleService lifecycleService;

    public KeyController(KeyLifecycleService lifecycleService) {
        this.lifecycleService = lifecycleService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public KeyResponse createKey(@Valid @RequestBody CreateKeyRequest request) {
        return lifecycleService.createKey(request);
    }

    @GetMapping
    public PageResponse<KeyVO> listKeys(@RequestParam(required = false) String state,
                                      @RequestParam(required = false) String type,
                                      @RequestParam(required = false) UUID ownerId,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return lifecycleService.listKeys(state, type, ownerId, page, size);
    }

    @GetMapping("/{id}/versions")
    public List<KeyVersionVO> listKeyVersions(@PathVariable UUID id) {
        return lifecycleService.listKeyVersions(id);
    }

    @PostMapping("/{id}/rotate")
    public KeyResponse rotateKey(@PathVariable UUID id) {
        return lifecycleService.rotateKey(id);
    }

    @PostMapping("/{id}/rollback")
    public KeyResponse rollbackKey(@PathVariable UUID id, @Valid @RequestBody RollbackRequest request) {
        return lifecycleService.rollbackKey(id, request.version(), request.reason());
    }

    @PostMapping("/{id}/revoke")
    public KeyResponse revokeKey(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return lifecycleService.revokeKey(id, request.reason());
    }

    @PostMapping("/{id}/destroy")
    public KeyResponse destroyKey(@PathVariable UUID id, @Valid @RequestBody DestroyRequest request) {
        return lifecycleService.destroyKey(id, request.reason(), request.confirmName());
    }

    @PatchMapping("/{id}/quota")
    public KeyResponse updateKeyQuota(@PathVariable UUID id, @Valid @RequestBody KeyQuotaRequest request) {
        return lifecycleService.updateKeyQuota(id, request.limit(), request.cap());
    }
}
