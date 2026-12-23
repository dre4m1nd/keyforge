/**
 * EnvelopeCodec 的 KFEN 信封编解码与校验测试。
 */
package com.keyforge.service.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.keyforge.TestProperties;
import com.keyforge.common.exception.ApiException;
import com.keyforge.pojo.enums.ErrorCodeEnum;

import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EnvelopeCodecTest {

    private final EnvelopeCodec codec = new EnvelopeCodec(TestProperties.of(null));

    @Test
    void emptyPlaintextRoundTripsWithFiftyNineByteEnvelope() {
        byte[] nonce = new byte[12];
        byte[] header = codec.buildHeaderBytes(UUID.randomUUID(), 1, nonce, 0);
        byte[] envelope = codec.encodeEnvelope(header, new byte[0], new byte[16]);

        assertEquals(59, envelope.length);
        EnvelopeCodec.ParsedEnvelope parsed = codec.decodeEnvelope(envelope);
        assertEquals(0, parsed.header().ciphertextLength());
        assertEquals(1, parsed.header().keyVersion());
        assertEquals(31, parsed.associatedData().length);
        assertArrayEquals(nonce, parsed.header().nonce());
    }

    @Test
    void oneKilobyteRoundTripsAndAadIsHeaderWithoutNonce() {
        byte[] ciphertext = new byte[1024];
        Arrays.fill(ciphertext, (byte) 0x5a);
        byte[] nonce = new byte[12];
        Arrays.fill(nonce, (byte) 0x11);
        UUID keyId = UUID.randomUUID();
        byte[] header = codec.buildHeaderBytes(keyId, 7, nonce, ciphertext.length);
        byte[] envelope = codec.encodeEnvelope(header, ciphertext, new byte[16]);

        EnvelopeCodec.ParsedEnvelope parsed = codec.decodeEnvelope(envelope);
        assertArrayEquals(ciphertext, parsed.ciphertext());
        assertEquals(keyId, parsed.header().keyId());
        assertEquals(7, parsed.header().keyVersion());
        byte[] expectedAad = new byte[31];
        System.arraycopy(envelope, 0, expectedAad, 0, 27);
        System.arraycopy(envelope, 39, expectedAad, 27, 4);
        assertArrayEquals(expectedAad, parsed.associatedData());
    }

    @Test
    void truncationAndTrailingByteAreRejected() {
        byte[] header = codec.buildHeaderBytes(UUID.randomUUID(), 1, new byte[12], 5);
        byte[] envelope = codec.encodeEnvelope(header, new byte[5], new byte[16]);

        assertCode(ErrorCodeEnum.INVALID_REQUEST, () -> codec.decodeEnvelope(Arrays.copyOf(envelope, envelope.length - 1)));
        byte[] appended = Arrays.copyOf(envelope, envelope.length + 1);
        assertCode(ErrorCodeEnum.INVALID_REQUEST, () -> codec.decodeEnvelope(appended));
    }

    @Test
    void unknownMagicVersionAndAlgorithmAreRejected() {
        byte[] header = codec.buildHeaderBytes(UUID.randomUUID(), 1, new byte[12], 0);
        byte[] envelope = codec.encodeEnvelope(header, new byte[0], new byte[16]);

        byte[] badMagic = envelope.clone();
        badMagic[0] = 0;
        assertCode(ErrorCodeEnum.INVALID_REQUEST, () -> codec.decodeEnvelope(badMagic));

        byte[] badVersion = envelope.clone();
        badVersion[4] = 9;
        assertCode(ErrorCodeEnum.UNSUPPORTED, () -> codec.decodeEnvelope(badVersion));

        byte[] badAlg = envelope.clone();
        badAlg[5] = 9;
        assertCode(ErrorCodeEnum.UNSUPPORTED, () -> codec.decodeEnvelope(badAlg));

        byte[] badPurpose = envelope.clone();
        badPurpose[26] = 9;
        assertCode(ErrorCodeEnum.UNSUPPORTED, () -> codec.decodeEnvelope(badPurpose));
    }

    @Test
    void ciphertextLengthMismatchIsRejected() {
        byte[] header = codec.buildHeaderBytes(UUID.randomUUID(), 1, new byte[12], 5);
        byte[] envelope = codec.encodeEnvelope(header, new byte[5], new byte[16]);
        envelope[39] = 0;
        envelope[40] = 0;
        envelope[41] = 0;
        envelope[42] = 0;
        assertCode(ErrorCodeEnum.INVALID_REQUEST, () -> codec.decodeEnvelope(envelope));
    }

    private static void assertCode(ErrorCodeEnum expected, Runnable action) {
        ApiException exception = assertThrows(ApiException.class, action::run);
        assertEquals(expected, exception.errorCode());
    }
}
