package com.keyforge.crypto;

import com.keyforge.crypto.dto.PublicKeyView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/crypto", "/crypto"})
public class PublicKeyController {

    private final CryptoService cryptoService;

    public PublicKeyController(CryptoService cryptoService) {
        this.cryptoService = cryptoService;
    }

    @GetMapping("/public-keys/{keyId}")
    public PublicKeyView publicKey(@PathVariable String keyId) {
        return cryptoService.publicKey(keyId);
    }
}
