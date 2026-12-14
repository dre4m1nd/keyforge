package com.keyforge.keymgmt;

import com.keyforge.auth.ActorProvider;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.keymgmt.dto.AclPatchRequest;
import com.keyforge.keymgmt.dto.CreateKeyRequest;
import com.keyforge.keymgmt.dto.DestroyRequest;
import com.keyforge.keymgmt.dto.KeyResponse;
import com.keyforge.keymgmt.dto.KeyVersionView;
import com.keyforge.keymgmt.dto.KeyView;
import com.keyforge.keymgmt.dto.ReasonRequest;
import com.keyforge.keymgmt.dto.UsageView;
import cn.dev33.satoken.annotation.SaCheckRole;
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
    private final ActorProvider actorProvider;

    public KeyController(KeyLifecycleService lifecycleService, ActorProvider actorProvider) {
        this.lifecycleService = lifecycleService;
        this.actorProvider = actorProvider;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckRole("ADMIN")
    public KeyResponse create(@Valid @RequestBody CreateKeyRequest request) {
        return lifecycleService.create(request);
    }

    @GetMapping
    public PageResponse<KeyView> list(@RequestParam(required = false) String state,
                                      @RequestParam(required = false) String type,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return lifecycleService.list(actorProvider.current(), state, type, page, size);
    }

    @GetMapping("/{id}")
    public KeyView get(@PathVariable UUID id) {
        return lifecycleService.get(actorProvider.current(), id);
    }

    @GetMapping("/{id}/versions")
    public List<KeyVersionView> versions(@PathVariable UUID id) {
        return lifecycleService.versions(actorProvider.current(), id);
    }

    @GetMapping("/{id}/usage")
    public UsageView usage(@PathVariable UUID id) {
        return lifecycleService.usage(actorProvider.current(), id);
    }

    @PostMapping("/{id}/rotate")
    @SaCheckRole("ADMIN")
    public KeyResponse rotate(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return lifecycleService.rotate(id, request.reason());
    }

    @PostMapping("/{id}/versions/{version}/activate")
    @SaCheckRole("ADMIN")
    public KeyResponse activate(@PathVariable UUID id, @PathVariable int version,
                                @Valid @RequestBody ReasonRequest request) {
        return lifecycleService.activateVersion(id, version, request.reason());
    }

    @PostMapping("/{id}/revoke")
    @SaCheckRole("ADMIN")
    public KeyResponse revoke(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return lifecycleService.revoke(id, request.reason());
    }

    @PostMapping("/{id}/destroy")
    @SaCheckRole("ADMIN")
    public KeyResponse destroy(@PathVariable UUID id, @Valid @RequestBody DestroyRequest request) {
        return lifecycleService.destroy(id, request.reason(), request.confirmName());
    }

    @PatchMapping("/{id}/acl")
    @SaCheckRole("ADMIN")
    public void updateAcl(@PathVariable UUID id, @RequestBody AclPatchRequest request) {
        lifecycleService.updateAcl(id, request);
    }
}
