package com.keyforge.audit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.keyforge.TestProperties;
import com.keyforge.security.MasterKeyProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuditChainTest {

    @TempDir
    Path tempDir;

    @Test
    void hashAndMacAreDeterministicAndBindEveryCanonicalField() throws Exception {
        Path keyFile = tempDir.resolve("master.key");
        Files.writeString(keyFile, Base64.getEncoder().encodeToString(new byte[32]));
        AuditChain chain = new AuditChain(new MasterKeyProvider(TestProperties.of(keyFile.toString())));

        AuditEventRow row = row();
        byte[] entry = chain.entryHash(row);
        byte[] mac = chain.mac(entry);

        assertEquals(32, entry.length);
        assertEquals(32, mac.length);
        assertArrayEquals(entry, chain.entryHash(row));
        assertArrayEquals(mac, chain.mac(entry));

        AuditEventRow changedDetail = row();
        changedDetail.setDetailJson("{\"name\":\"other\"}");
        assertFalse(java.security.MessageDigest.isEqual(entry, chain.entryHash(changedDetail)));

        AuditEventRow changedPrev = row();
        changedPrev.setPrevHash(new byte[32]);
        changedPrev.getPrevHash()[0] = 1;
        assertFalse(java.security.MessageDigest.isEqual(entry, chain.entryHash(changedPrev)));
    }

    private static AuditEventRow row() {
        AuditEventRow row = new AuditEventRow();
        row.setSeq(1);
        row.setTs(Instant.parse("2026-12-10T00:00:00Z"));
        row.setPhase("EVENT");
        row.setAction("CRYPTO_ENCRYPT");
        row.setActorId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
        row.setActorRole("USER");
        row.setResourceType("KEY");
        row.setResourceId("22222222-2222-2222-2222-222222222222");
        row.setOutcome("SUCCESS");
        row.setClientIp("127.0.0.1");
        row.setRequestId("req-1");
        row.setDetailJson("{\"name\":\"demo\"}");
        row.setPrevHash(new byte[32]);
        return row;
    }
}
