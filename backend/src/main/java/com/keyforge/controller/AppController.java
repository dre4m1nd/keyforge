/**
 * 接口接入应用管理接口：应用、凭证与密钥授权的增删改查。
 */
package com.keyforge.controller;

import com.keyforge.pojo.vo.AppVO;
import com.keyforge.service.AppService;
import com.keyforge.pojo.request.CreateAppRequest;
import com.keyforge.pojo.request.CreateCredentialRequest;
import com.keyforge.pojo.response.CredentialSecretResponse;
import com.keyforge.pojo.vo.CredentialVO;
import com.keyforge.pojo.request.GrantRequest;
import com.keyforge.pojo.request.UpdateAppRequest;
import com.keyforge.pojo.request.UpdateCredentialRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/apps", "/apps"})
public class AppController {

    private final AppService appService;

    public AppController(AppService appService) {
        this.appService = appService;
    }

    @GetMapping
    public List<AppVO> list() {
        return appService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AppVO create(@RequestBody CreateAppRequest request) {
        return appService.create(request);
    }

    @PatchMapping("/{id}")
    public AppVO update(@PathVariable UUID id, @RequestBody UpdateAppRequest request) {
        return appService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public AppVO revoke(@PathVariable UUID id) {
        return appService.revoke(id);
    }

    @PostMapping("/{id}/credentials")
    @ResponseStatus(HttpStatus.CREATED)
    public CredentialSecretResponse createCredential(
            @PathVariable UUID id, @RequestBody(required = false) CreateCredentialRequest request) {
        return appService.createCredential(id, request);
    }

    @PatchMapping("/{id}/credentials/{credentialId}")
    public CredentialVO updateCredential(
            @PathVariable UUID id, @PathVariable UUID credentialId,
            @RequestBody UpdateCredentialRequest request) {
        return appService.updateCredentialNote(id, credentialId, request);
    }

    @DeleteMapping("/{id}/credentials/{credentialId}")
    public CredentialVO revokeCredential(@PathVariable UUID id, @PathVariable UUID credentialId) {
        return appService.revokeCredential(id, credentialId);
    }

    @PutMapping("/{id}/grants/{keyId}")
    public AppVO putGrant(@PathVariable UUID id, @PathVariable UUID keyId,
                            @RequestBody GrantRequest request) {
        return appService.putGrant(id, keyId, request);
    }

    @DeleteMapping("/{id}/grants/{keyId}")
    public AppVO deleteGrant(@PathVariable UUID id, @PathVariable UUID keyId) {
        return appService.deleteGrant(id, keyId);
    }
}
