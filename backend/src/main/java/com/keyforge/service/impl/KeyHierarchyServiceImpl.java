/**
 * 密钥层级（MK→KEK→密钥材料）服务实现。
 */
package com.keyforge.service.impl;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.Security;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.params.ECPublicKeyParameters;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.util.BigIntegers;
import org.springframework.stereotype.Service;

import com.keyforge.common.exception.ApiException;
import com.keyforge.mapper.KekMapper;
import com.keyforge.pojo.entity.KekDO;
import com.keyforge.pojo.enums.ErrorCodeEnum;
import com.keyforge.security.MasterKeyProvider;
import com.keyforge.service.KeyHierarchyService;

/**
 * 密钥层级服务实现：负责 KEK 的初始化与按版本解包，以及用户密钥材料的生成、
 * 使用 KEK 的包裹与解包。临时 KEK 和私钥材料仅在方法调用期间存在于内存，
 * 并在 finally 中清零。
 */
@Service
public class KeyHierarchyServiceImpl implements KeyHierarchyService {

    /** kek 表访问入口，按版本读取已包裹的 KEK。 */
    private final KekMapper kekMapper;

    /** 主密钥读取组件，提供派生出的 KEK 包裹密钥。 */
    private final MasterKeyProvider masterKeyProvider;

    /** 安全随机数来源，用于生成 KEK、SM4 密钥和 nonce。 */
    private final RandomSource randomSource;

    /** 统一时钟，用于记录 KEK 创建时间。 */
    private final Clock clock;

    /**
     * 创建密钥层级服务，并确保 BouncyCastle 密码提供者已注册。
     *
     * @param kekMapper         KEK 持久化访问器
     * @param masterKeyProvider 主密钥与派生密钥提供器
     * @param randomSource      安全随机数来源
     * @param clock             统一时钟
     */
    public KeyHierarchyServiceImpl(KekMapper kekMapper, MasterKeyProvider masterKeyProvider,
            RandomSource randomSource, Clock clock) {
        this.kekMapper = kekMapper;
        this.masterKeyProvider = masterKeyProvider;
        this.randomSource = randomSource;
        this.clock = clock;
        if (Security.getProvider("BC") == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    /**
     * 确保系统中存在唯一的 ACTIVE KEK，并返回其版本号。
     *
     * <p>
     * 首次调用时生成 16 字节随机 KEK，使用主密钥派生的 {@code kekWrapKey} 做 SM4-GCM
     * 包裹后写入 {@code kek} 表；后续调用直接复用已经存在的 ACTIVE 版本。方法加锁以保证
     * 同一实例内的初始化不会并发执行。
     *
     * @return 当前 ACTIVE KEK 的版本号
     * @throws IllegalStateException 数据库中检测到多个 ACTIVE KEK 时抛出
     */
    public synchronized int ensureKeyEncryptionKey() {
        List<KekDO> active = kekMapper.listActive();
        if (active.size() > 1) {
            throw new IllegalStateException("multiple active KEKs detected; manual recovery required");
        }
        if (!active.isEmpty()) {
            return active.get(0).getVersion();
        }
        int version = 1;
        byte[] kek = randomSource.nextBytes(16);
        byte[] nonce = randomSource.nextNonce();
        byte[] aad = ByteBuffer.allocate(9)
                .put("KFKEK".getBytes(StandardCharsets.US_ASCII))
                .putInt(version)
                .array();
        byte[] blob;
        try {
            blob = encryptWithSm4Gcm(masterKeyProvider.getKekWrapKey(), nonce, aad, kek);
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
        KekDO row = new KekDO();
        row.setVersion(version);
        row.setWrappedKey(blob);
        row.setWrapNonce(nonce);
        row.setState("ACTIVE");
        row.setCreatedAt(Instant.now(clock));
        kekMapper.insertKek(row);
        return version;
    }

    /**
     * 按密钥类型生成新的密钥材料。
     *
     * <p>
     * 对称类型生成 16 字节 SM4 密钥，不返回公钥材料；非对称类型在 SM2P256V1 曲线上
     * 生成密钥对，返回 32 字节私钥标量和未压缩公钥点。
     *
     * @param type 密钥类型，支持 {@code SYMMETRIC} 和 {@code ASYMMETRIC}
     * @return 包含私钥材料和可选公钥材料的生成结果
     * @throws ApiException 类型不受支持时抛出 {@code KF-3001}
     */
    public GeneratedMaterial generateKeyMaterial(String type) {
        if ("SYMMETRIC".equals(type)) {
            return new GeneratedMaterial(randomSource.nextBytes(16), null);
        }
        if (!"ASYMMETRIC".equals(type)) {
            throw new ApiException(ErrorCodeEnum.INVALID_REQUEST, "unsupported key type");
        }
        X9ECParameters curve = GMNamedCurves.getByName("sm2p256v1");
        ECDomainParameters domain = new ECDomainParameters(curve.getCurve(), curve.getG(), curve.getN(),
                curve.getH());
        ECKeyPairGenerator generator = new ECKeyPairGenerator();
        generator.init(new ECKeyGenerationParameters(domain, new java.security.SecureRandom()));
        AsymmetricCipherKeyPair pair = generator.generateKeyPair();
        BigInteger d = ((ECPrivateKeyParameters) pair.getPrivate()).getD();
        byte[] scalar = BigIntegers.asUnsignedByteArray(32, d);
        byte[] point = ((ECPublicKeyParameters) pair.getPublic()).getQ().getEncoded(false);
        return new GeneratedMaterial(scalar, point);
    }

    /**
     * 使用指定版本的 KEK 包裹用户密钥材料。
     *
     * <p>
     * 先用主密钥派生的包裹密钥解出 {@code kekVersion} 对应的 KEK，再用 SM4-GCM
     * 加密传入的私钥材料。AAD 绑定 keyId、密钥版本、类型和算法标识，防止密文被
     * 移植到其他密钥或版本；方法结束时清零临时 KEK。
     *
     * @param keyId      密钥 UUID
     * @param version    密钥版本号
     * @param type       密钥类型
     * @param algId      算法标识
     * @param material   待包裹的私钥材料
     * @param kekVersion 使用的 KEK 版本
     * @return 包裹后的 blob 及其对应的 KEK 版本
     */
    public WrappedMaterial wrapKeyMaterial(UUID keyId, int version, String type, int algId, byte[] material,
            int kekVersion) {
        byte[] kek = unwrapKeyEncryptionKey(kekVersion);
        byte[] nonce = randomSource.nextNonce();
        byte[] aad = buildKeyMaterialAad(keyId, version, type, algId);
        byte[] blob;
        try {
            blob = encryptWithSm4Gcm(kek, nonce, aad, material);
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
        return new WrappedMaterial(blob, kekVersion);
    }

    /**
     * 使用指定版本的 KEK 解开用户密钥材料。
     *
     * <p>
     * 校验 blob 中的 nonce、密文和 GCM tag，并使用与包裹时相同的 AAD 验证
     * keyId、版本、类型和算法绑定关系。解出的明文密钥材料仅返回给密码运算调用方。
     *
     * @param keyId      密钥 UUID
     * @param version    密钥版本号
     * @param type       密钥类型
     * @param algId      算法标识
     * @param blob       {@code nonce + ciphertext + tag} 形式的包裹密文
     * @param kekVersion 使用的 KEK 版本
     * @return 解包后的明文密钥材料
     * @throws ApiException blob 格式或完整性校验失败时抛出 {@code KF-3002}
     */
    public byte[] unwrapKeyMaterial(UUID keyId, int version, String type, int algId, byte[] blob, int kekVersion) {
        byte[] kek = unwrapKeyEncryptionKey(kekVersion);
        try {
            return decryptWithSm4Gcm(kek, buildKeyMaterialAad(keyId, version, type, algId), blob);
        } finally {
            Arrays.fill(kek, (byte) 0);
        }
    }

    /**
     * 解密指定版本的 KEK 密文。
     *
     * @param kekVersion KEK 版本号
     * @return 解密后的 KEK 明文
     * @throws ApiException KEK 不存在、非 ACTIVE 或完整性校验失败时抛出
     */
    private byte[] unwrapKeyEncryptionKey(int kekVersion) {
        KekDO row = kekMapper.getByVersion(kekVersion);
        if (row == null || !"ACTIVE".equals(row.getState()) || row.getWrappedKey() == null) {
            throw new ApiException(ErrorCodeEnum.INTERNAL, "active KEK is unavailable");
        }
        byte[] aad = ByteBuffer.allocate(9)
                .put("KFKEK".getBytes(StandardCharsets.US_ASCII))
                .putInt(kekVersion)
                .array();
        try {
            return decryptWithSm4Gcm(masterKeyProvider.getKekWrapKey(), aad, row.getWrappedKey());
        } catch (ApiException e) {
            throw new ApiException(ErrorCodeEnum.INTEGRITY_FAILED, "wrapped key integrity check failed");
        }
    }

    /**
     * 构造用户密钥材料包裹时使用的 28 字节 AAD。
     *
     * <p>
     * 格式为 {@code KFWRAP(6B) + keyId(16B) + version(4B) + type(1B) + algId(1B)}，
     * 用于把密文绑定到具体的密钥版本和算法。
     *
     * @return AAD 字节数组
     */
    private static byte[] buildKeyMaterialAad(UUID keyId, int version, String type, int algId) {
        byte typeByte = (byte) ("SYMMETRIC".equals(type) ? 1 : 2);
        ByteBuffer buffer = ByteBuffer.allocate(28);
        buffer.put("KFWRAP".getBytes(StandardCharsets.US_ASCII));
        buffer.putLong(keyId.getMostSignificantBits());
        buffer.putLong(keyId.getLeastSignificantBits());
        buffer.putInt(version);
        buffer.put(typeByte);
        buffer.put((byte) algId);
        return buffer.array();
    }

    /**
     * 使用 SM4-GCM 加密并返回 {@code nonce + ciphertext + tag} 格式的结果。
     *
     * @param key       SM4 密钥
     * @param nonce     12 字节 nonce
     * @param aad       附加认证数据
     * @param plaintext 明文
     * @return 包含 nonce、密文和 16 字节 GCM tag 的 blob
     * @throws ApiException 加密执行失败时抛出 {@code KF-5001}
     */
    private static byte[] encryptWithSm4Gcm(byte[] key, byte[] nonce, byte[] aad, byte[] plaintext) {
        try {
            Cipher cipher = Cipher.getInstance("SM4/GCM/NoPadding", "BC");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "SM4"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad);
            byte[] ciphertext = cipher.doFinal(plaintext);
            ByteBuffer out = ByteBuffer.allocate(nonce.length + ciphertext.length);
            out.put(nonce).put(ciphertext);
            return out.array();
        } catch (Exception e) {
            throw new ApiException(ErrorCodeEnum.INTERNAL, "key wrapping failed");
        }
    }

    /**
     * 使用 SM4-GCM 解密 {@code nonce + ciphertext + tag} 格式的 blob。
     *
     * <p>
     * nonce 取 blob 前 12 字节，剩余部分作为密文和 tag 一并交给 GCM 验证；
     * AAD 必须与加密时完全一致。
     *
     * @param key  SM4 密钥
     * @param aad  附加认证数据
     * @param blob 包裹密文
     * @return 解密后的明文
     * @throws ApiException blob 过短、GCM 校验失败或解密失败时抛出 {@code KF-3002}
     */
    private static byte[] decryptWithSm4Gcm(byte[] key, byte[] aad, byte[] blob) {
        if (blob == null || blob.length < 12 + 16) {
            throw new ApiException(ErrorCodeEnum.INTEGRITY_FAILED, "wrapped key integrity check failed");
        }
        byte[] nonce = Arrays.copyOfRange(blob, 0, 12);
        byte[] ciphertext = Arrays.copyOfRange(blob, 12, blob.length);
        try {
            Cipher cipher = Cipher.getInstance("SM4/GCM/NoPadding", "BC");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "SM4"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad);
            return cipher.doFinal(ciphertext);
        } catch (Exception e) {
            throw new ApiException(ErrorCodeEnum.INTEGRITY_FAILED, "wrapped key integrity check failed");
        }
    }
}
