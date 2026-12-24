/**
 * key_version 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.keyforge.pojo.entity.KeyVersionDO;

public interface KeyVersionMapper {

    @Select("SELECT * FROM key_version WHERE key_id = #{keyId} AND version = #{version}")
    KeyVersionDO getByKeyIdAndVersion(@Param("keyId") UUID keyId, @Param("version") int version);

    @Select("SELECT * FROM key_version WHERE key_id = #{keyId} ORDER BY version DESC")
    List<KeyVersionDO> listByKeyId(UUID keyId);

    @Select("SELECT COALESCE(max(version), 0) FROM key_version WHERE key_id = #{keyId}")
    int getMaxVersion(UUID keyId);

    @Insert("""
            INSERT INTO key_version (key_id, version, wrapped_material, wrap_kek_version,
                                     public_material, created_at)
            VALUES (#{keyId}, #{version}, #{wrappedMaterial}, #{wrapKekVersion}, #{publicMaterial},
                    #{createdAt})
            """)
    int insertKeyVersion(KeyVersionDO row);

    @Update("""
            UPDATE key_version
            SET wrapped_material = NULL, public_material = NULL
            WHERE key_id = #{keyId}
            """)
    int clearKeyMaterials(UUID keyId);
}
