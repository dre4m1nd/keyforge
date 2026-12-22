/**
 * KFEN 信封头编解码与格式校验组件。
 */
package com.keyforge.service.impl;

import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Component;

@Component
public class EnvelopeCodec {

    public static final int HEADER_LENGTH = 43;
    public static final int TAG_LENGTH = 16;
    public static final int TOTAL_OVERHEAD = HEADER_LENGTH + TAG_LENGTH;
    public static final int NONCE_LENGTH = 12;
    private static final byte FORMAT_VERSION = 1;
    private static final byte ALG_SM4_GCM_128 = 1;
    private static final byte PURPOSE_ENCRYPT = 1;

    private final int maxPayloadBytes;

    public EnvelopeCodec(com.keyforge.config.KeyForgeProperties properties) {
        this.maxPayloadBytes = properties.maxPayloadBytes();
        if (java.security.Security.getProvider("BC") == null) {
            java.security.Security.addProvider(new BouncyCastleProvider());
        }
    }

    public record Header(UUID keyId, int keyVersion, byte purpose, byte[] nonce, int ciphertextLength) {
    }

    public record Parsed(Header header, byte[] headerBytes, byte[] ciphertext, byte[] tag, byte[] aad,
                         byte[] raw) {
    }

    public byte[] buildHeader(UUID keyId, int keyVersion, byte[] nonce, int ciphertextLength) {
        if (nonce == null || nonce.length != NONCE_LENGTH) {
            throw new ApiException(ErrorCode.INTERNAL, "nonce length is invalid");
        }
        if (keyVersion < 1 || ciphertextLength < 0 || ciphertextLength > maxPayloadBytes) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE);
        }
        ByteBuffer buffer = ByteBuffer.allocate(HEADER_LENGTH);
        buffer.put("KFEN".getBytes(StandardCharsets.US_ASCII));
        buffer.put(FORMAT_VERSION);
        buffer.put(ALG_SM4_GCM_128);
        buffer.putLong(keyId.getMostSignificantBits());
        buffer.putLong(keyId.getLeastSignificantBits());
        buffer.putInt(keyVersion);
        buffer.put(PURPOSE_ENCRYPT);
        buffer.put(nonce);
        buffer.putInt(ciphertextLength);
        return buffer.array();
    }

    public byte[] aad(byte[] headerBytes) {
        return concat(Arrays.copyOfRange(headerBytes, 0, 27), Arrays.copyOfRange(headerBytes, 39, 43));
    }

    public byte[] encode(byte[] headerBytes, byte[] ciphertext, byte[] tag) {
        if (tag.length != TAG_LENGTH) {
            throw new ApiException(ErrorCode.INTERNAL, "tag length is invalid");
        }
        ByteBuffer buffer = ByteBuffer.allocate(headerBytes.length + ciphertext.length + tag.length);
        buffer.put(headerBytes).put(ciphertext).put(tag);
        return buffer.array();
    }

    public Parsed decode(byte[] raw) {
        if (raw == null || raw.length < TOTAL_OVERHEAD) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "envelope is truncated");
        }
        if (raw[0] != 'K' || raw[1] != 'F' || raw[2] != 'E' || raw[3] != 'N') {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "envelope magic is invalid");
        }
        if (raw[4] != FORMAT_VERSION) {
            throw new ApiException(ErrorCode.UNSUPPORTED, "envelope format version is unsupported");
        }
        if (raw[5] != ALG_SM4_GCM_128) {
            throw new ApiException(ErrorCode.UNSUPPORTED, "envelope algorithm is unsupported");
        }
        if (raw[26] != PURPOSE_ENCRYPT) {
            throw new ApiException(ErrorCode.UNSUPPORTED, "envelope purpose is unsupported");
        }
        ByteBuffer buffer = ByteBuffer.wrap(raw);
        byte[] header = Arrays.copyOfRange(raw, 0, HEADER_LENGTH);
        buffer.position(6);
        long msb = buffer.getLong();
        long lsb = buffer.getLong();
        int keyVersion = buffer.getInt();
        buffer.get();
        byte[] nonce = new byte[NONCE_LENGTH];
        buffer.get(nonce);
        int ciphertextLength = buffer.getInt();
        if (keyVersion < 1) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "envelope key version is invalid");
        }
        if (ciphertextLength < 0 || ciphertextLength > maxPayloadBytes) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "envelope ciphertext length is invalid");
        }
        int expected = HEADER_LENGTH + ciphertextLength + TAG_LENGTH;
        if (raw.length != expected) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "envelope length does not match its header");
        }
        byte[] ciphertext = Arrays.copyOfRange(raw, HEADER_LENGTH, HEADER_LENGTH + ciphertextLength);
        byte[] tag = Arrays.copyOfRange(raw, HEADER_LENGTH + ciphertextLength, raw.length);
        Header parsedHeader = new Header(new UUID(msb, lsb), keyVersion, raw[26], nonce, ciphertextLength);
        return new Parsed(parsedHeader, header, ciphertext, tag, aad(header), raw);
    }

    private static byte[] concat(byte[] left, byte[] right) {
        byte[] out = new byte[left.length + right.length];
        System.arraycopy(left, 0, out, 0, left.length);
        System.arraycopy(right, 0, out, left.length, right.length);
        return out;
    }
}
