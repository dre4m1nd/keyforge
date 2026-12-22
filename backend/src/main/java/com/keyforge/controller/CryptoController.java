/**
 * 密码运算接口：加密、解密、签名、验签与 SM2 公钥导出。
 */
package com.keyforge.controller;

import com.keyforge.pojo.request.DecryptRequest;
import com.keyforge.service.CryptoService;
import com.keyforge.pojo.response.DecryptResponse;
import com.keyforge.pojo.request.EncryptRequest;
import com.keyforge.pojo.response.EncryptResponse;
import com.keyforge.pojo.vo.PublicKeyVO;
import com.keyforge.pojo.request.SignRequest;
import com.keyforge.pojo.response.SignResponse;
import com.keyforge.pojo.request.VerifyRequest;
import com.keyforge.pojo.response.VerifyResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/crypto", "/crypto"})
public class CryptoController {

    private final CryptoService cryptoService;

    public CryptoController(CryptoService cryptoService) {
        this.cryptoService = cryptoService;
    }

    @PostMapping("/encrypt")
    public EncryptResponse encrypt(@Valid @RequestBody EncryptRequest request) {
        return cryptoService.encrypt(request);
    }

    @PostMapping("/decrypt")
    public DecryptResponse decrypt(@Valid @RequestBody DecryptRequest request) {
        return cryptoService.decrypt(request);
    }

    @PostMapping("/sign")
    public SignResponse sign(@Valid @RequestBody SignRequest request) {
        return cryptoService.sign(request);
    }

    @PostMapping("/verify")
    public VerifyResponse verify(@Valid @RequestBody VerifyRequest request) {
        return cryptoService.verify(request);
    }

    @GetMapping("/public-keys/{keyId}")
    public PublicKeyVO publicKey(@PathVariable String keyId) {
        return cryptoService.publicKey(keyId);
    }
}
