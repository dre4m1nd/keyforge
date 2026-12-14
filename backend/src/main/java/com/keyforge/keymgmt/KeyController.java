package com.keyforge.keymgmt;

import com.keyforge.common.PageResponse;
import com.keyforge.keymgmt.dto.CreateKeyRequest;
import com.keyforge.keymgmt.dto.DestroyRequest;
import com.keyforge.keymgmt.dto.KeyQuotaRequest;
import com.keyforge.keymgmt.dto.KeyResponse;
import com.keyforge.keymgmt.dto.KeyVersionView;
import com.keyforge.keymgmt.dto.KeyView;
import com.keyforge.keymgmt.dto.ReasonRequest;
import com.keyforge.keymgmt.dto.RollbackRequest;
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
    public PageResponse<KeyView> list(@RequestParam(required = false) String state,
                                      @RequestParam(required = false) String type,
                                      @RequestParam(required = false) UUID ownerId,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return lifecycleService.list(state, type, ownerId, page, size);
    }

    @GetMapping("/{id}/versions")
    public List<KeyVersionView> versions(@PathVariable UUID id) {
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
