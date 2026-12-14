package com.keyforge.crypto;

import com.keyforge.crypto.dto.DecryptRequest;
import com.keyforge.crypto.dto.DecryptResponse;
import com.keyforge.crypto.dto.EncryptRequest;
import com.keyforge.crypto.dto.EncryptResponse;
import com.keyforge.crypto.dto.PublicKeyView;
import com.keyforge.crypto.dto.SignRequest;
import com.keyforge.crypto.dto.SignResponse;
import com.keyforge.crypto.dto.VerifyRequest;
import com.keyforge.crypto.dto.VerifyResponse;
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
    public PublicKeyView publicKey(@PathVariable String keyId) {
        return cryptoService.publicKey(keyId);
    }
}
