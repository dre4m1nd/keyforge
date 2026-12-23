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
@RequestMapping("/api/v1/apps")
public class AppController {

    private final AppService appService;

    public AppController(AppService appService) {
        this.appService = appService;
    }

    @GetMapping
    public List<AppVO> listApps() {
        return appService.listApps();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AppVO createApp(@RequestBody CreateAppRequest request) {
        return appService.createApp(request);
    }

    @PatchMapping("/{id}")
    public AppVO updateApp(@PathVariable UUID id, @RequestBody UpdateAppRequest request) {
        return appService.updateApp(id, request);
    }

    @DeleteMapping("/{id}")
    public AppVO revokeApp(@PathVariable UUID id) {
        return appService.revokeApp(id);
    }

    @PostMapping("/{id}/credentials")
    @ResponseStatus(HttpStatus.CREATED)
    public CredentialSecretResponse createAppCredential(
            @PathVariable UUID id, @RequestBody(required = false) CreateCredentialRequest request) {
        return appService.createAppCredential(id, request);
    }

    @PatchMapping("/{id}/credentials/{credentialId}")
    public CredentialVO updateAppCredentialNote(
            @PathVariable UUID id, @PathVariable UUID credentialId,
            @RequestBody UpdateCredentialRequest request) {
        return appService.updateAppCredentialNote(id, credentialId, request);
    }

    @DeleteMapping("/{id}/credentials/{credentialId}")
    public CredentialVO revokeAppCredential(@PathVariable UUID id, @PathVariable UUID credentialId) {
        return appService.revokeAppCredential(id, credentialId);
    }

    @PutMapping("/{id}/grants/{keyId}")
    public AppVO saveAppGrant(@PathVariable UUID id, @PathVariable UUID keyId,
                            @RequestBody GrantRequest request) {
        return appService.saveAppGrant(id, keyId, request);
    }

    @DeleteMapping("/{id}/grants/{keyId}")
    public AppVO deleteAppGrant(@PathVariable UUID id, @PathVariable UUID keyId) {
        return appService.deleteAppGrant(id, keyId);
    }
}
