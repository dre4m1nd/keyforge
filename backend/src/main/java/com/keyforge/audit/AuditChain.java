package com.keyforge.audit;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.bouncycastle.crypto.digests.SM3Digest;
import org.bouncycastle.crypto.macs.HMac;
import org.bouncycastle.crypto.params.KeyParameter;
import org.springframework.stereotype.Component;

@Component
public class AuditChain {

    private final byte[] auditKey;

    public AuditChain(com.keyforge.security.MasterKeyProvider masterKeyProvider) {
        this.auditKey = masterKeyProvider.auditMacKey();
    }

    public byte[] entryHash(AuditEventRow row) {
        String canonical = CanonicalJson.keysSeparated(
                String.valueOf(row.getSeq()),
                String.valueOf(row.getTs().toEpochMilli()),
                row.getPhase(),
                row.getAction(),
                row.getActorId() == null ? null : row.getActorId().toString(),
                row.getActorRole(),
                row.getResourceType(),
                row.getResourceId(),
                row.getOutcome(),
                row.getErrorCode(),
                row.getClientIp(),
                row.getRequestId(),
                row.getDetailJson());
        byte[] canonicalBytes = canonical.getBytes(StandardCharsets.UTF_8);
        SM3Digest digest = new SM3Digest();
        digest.update(canonicalBytes, 0, canonicalBytes.length);
        digest.update(row.getPrevHash(), 0, row.getPrevHash().length);
        byte[] out = new byte[digest.getDigestSize()];
        digest.doFinal(out, 0);
        return out;
    }

    public byte[] mac(byte[] entryHash) {
        HMac hmac = new HMac(new SM3Digest());
        hmac.init(new KeyParameter(auditKey));
        hmac.update(entryHash, 0, entryHash.length);
        byte[] out = new byte[hmac.getMacSize()];
        hmac.doFinal(out, 0);
        return out;
    }

    public void wipe() {
        Arrays.fill(auditKey, (byte) 0);
    }
}
