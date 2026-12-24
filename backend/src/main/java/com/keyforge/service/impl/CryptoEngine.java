/**
 * SM4-GCM、SM3 与 SM2 密码原语封装组件。
 */
package com.keyforge.service.impl;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.Security;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.params.ECPublicKeyParameters;
import org.bouncycastle.crypto.params.ParametersWithID;
import org.bouncycastle.crypto.signers.SM2Signer;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.math.ec.ECPoint;
import org.springframework.stereotype.Component;

import com.keyforge.common.exception.ApiException;
import com.keyforge.pojo.enums.ErrorCodeEnum;

@Component
public class CryptoEngine {

    public static final String SM2_USER_ID = "1234567812345678";

    public CryptoEngine() {
        if (Security.getProvider("BC") == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    public byte[] encrypt(byte[] dek, byte[] nonce, byte[] aad, byte[] plaintext) {
        requireDataEncryptionKey(dek);
        try {
            Cipher cipher = Cipher.getInstance("SM4/GCM/NoPadding", "BC");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(dek, "SM4"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad);
            return cipher.doFinal(plaintext);
        } catch (Exception e) {
            throw new ApiException(ErrorCodeEnum.INTERNAL, "encryption failed");
        }
    }

    public byte[] decrypt(byte[] dek, byte[] nonce, byte[] aad, byte[] ciphertext, byte[] tag) {
        requireDataEncryptionKey(dek);
        byte[] input = new byte[ciphertext.length + tag.length];
        System.arraycopy(ciphertext, 0, input, 0, ciphertext.length);
        System.arraycopy(tag, 0, input, ciphertext.length, tag.length);
        try {
            Cipher cipher = Cipher.getInstance("SM4/GCM/NoPadding", "BC");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(dek, "SM4"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad);
            return cipher.doFinal(input);
        } catch (Exception e) {
            throw new ApiException(ErrorCodeEnum.INTEGRITY_FAILED, "envelope integrity check failed");
        } finally {
            Arrays.fill(input, (byte) 0);
        }
    }

    public byte[] sign(byte[] privateScalar, byte[] message) {
        if (privateScalar == null || privateScalar.length != 32) {
            throw new ApiException(ErrorCodeEnum.INTERNAL, "SM2 private key is invalid");
        }
        try {
            ECPrivateKeyParameters privateKey = new ECPrivateKeyParameters(
                    new BigInteger(1, privateScalar), getCurveDomainParameters());
            SM2Signer signer = new SM2Signer();
            signer.init(true, new ParametersWithID(privateKey, getUserId()));
            signer.update(message, 0, message.length);
            return signer.generateSignature();
        } catch (Exception e) {
            throw new ApiException(ErrorCodeEnum.INTERNAL, "signing failed");
        }
    }

    public boolean verify(byte[] publicPoint, byte[] message, byte[] signatureBytes) {
        if (publicPoint == null || publicPoint.length != 65 || signatureBytes == null) {
            return false;
        }
        try {
            X9ECParameters curve = GMNamedCurves.getByName("sm2p256v1");
            ECPoint point = curve.getCurve().decodePoint(publicPoint);
            ECPublicKeyParameters publicKey = new ECPublicKeyParameters(point, getCurveDomainParameters());
            SM2Signer signer = new SM2Signer();
            signer.init(false, new ParametersWithID(publicKey, getUserId()));
            signer.update(message, 0, message.length);
            return signer.verifySignature(signatureBytes);
        } catch (Exception e) {
            return false;
        }
    }

    public byte[] computeSm3Digest(byte[] message) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SM3", "BC");
            return digest.digest(message);
        } catch (Exception e) {
            throw new ApiException(ErrorCodeEnum.INTERNAL, "SM3 is unavailable");
        }
    }

    private static byte[] getUserId() {
        return SM2_USER_ID.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }

    private static ECDomainParameters getCurveDomainParameters() {
        X9ECParameters curve = GMNamedCurves.getByName("sm2p256v1");
        return new ECDomainParameters(curve.getCurve(), curve.getG(), curve.getN(), curve.getH());
    }

    private static void requireDataEncryptionKey(byte[] dek) {
        if (dek == null || dek.length != 16) {
            throw new ApiException(ErrorCodeEnum.INTERNAL, "data key is invalid");
        }
    }
}
