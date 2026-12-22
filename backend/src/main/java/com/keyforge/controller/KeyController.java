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
@RequestMapping({"/api/v1/keys", "/keys"})
public class KeyController {

    private final KeyLifecycleService lifecycleService;

    public KeyController(KeyLifecycleService lifecycleService) {
        this.lifecycleService = lifecycleService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public KeyResponse create(@Valid @RequestBody CreateKeyRequest request) {
        return lifecycleService.create(request);
    }

    @GetMapping
    public PageResponse<KeyVO> list(@RequestParam(required = false) String state,
                                      @RequestParam(required = false) String type,
                                      @RequestParam(required = false) UUID ownerId,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return lifecycleService.list(state, type, ownerId, page, size);
    }

    @GetMapping("/{id}/versions")
    public List<KeyVersionVO> versions(@PathVariable UUID id) {
        return lifecycleService.versions(id);
    }

    @PostMapping("/{id}/rotate")
    public KeyResponse rotate(@PathVariable UUID id) {
        return lifecycleService.rotate(id);
    }

    @PostMapping("/{id}/rollback")
    public KeyResponse rollback(@PathVariable UUID id, @Valid @RequestBody RollbackRequest request) {
        return lifecycleService.rollback(id, request.version(), request.reason());
    }

    @PostMapping("/{id}/revoke")
    public KeyResponse revoke(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return lifecycleService.revoke(id, request.reason());
    }

    @PostMapping("/{id}/destroy")
    public KeyResponse destroy(@PathVariable UUID id, @Valid @RequestBody DestroyRequest request) {
        return lifecycleService.destroy(id, request.reason(), request.confirmName());
    }

    @PatchMapping("/{id}/quota")
    public KeyResponse quota(@PathVariable UUID id, @Valid @RequestBody KeyQuotaRequest request) {
        return lifecycleService.updateQuota(id, request.limit(), request.cap());
    }
}
