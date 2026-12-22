/**
 * 密钥层级服务接口：负责 KEK 管理与密钥材料的生成、包裹和解包。
 */
package com.keyforge.service;

import java.util.UUID;

public interface KeyHierarchyService {

    record GeneratedMaterial(byte[] privateMaterial, byte[] publicMaterial) {
    }

    record WrappedMaterial(byte[] blob, int kekVersion) {
    }

    int ALG_SM4_GCM_128 = 1;
    int ALG_SM2 = 2;

    int ensureKek();

    GeneratedMaterial generate(String type);

    WrappedMaterial wrap(UUID keyId, int version, String type, int algId, byte[] material, int kekVersion);

    byte[] unwrap(UUID keyId, int version, String type, int algId, byte[] blob, int kekVersion);
}
