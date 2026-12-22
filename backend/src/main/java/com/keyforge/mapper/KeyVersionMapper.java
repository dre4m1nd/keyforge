/**
 * key_version 表 MyBatis 访问接口。
 */
package com.keyforge.mapper;

import com.keyforge.pojo.entity.KeyVersionRow;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface KeyVersionMapper {

    @Select("SELECT * FROM key_version WHERE key_id = #{keyId} AND version = #{version}")
    KeyVersionRow find(@Param("keyId") UUID keyId, @Param("version") int version);

    @Select("SELECT * FROM key_version WHERE key_id = #{keyId} ORDER BY version DESC")
    List<KeyVersionRow> list(UUID keyId);

    @Select("SELECT COALESCE(max(version), 0) FROM key_version WHERE key_id = #{keyId}")
    int maxVersion(UUID keyId);

    @Insert("""
            INSERT INTO key_version (key_id, version, wrapped_material, wrap_kek_version,
                                     public_material, created_at)
            VALUES (#{keyId}, #{version}, #{wrappedMaterial}, #{wrapKekVersion}, #{publicMaterial},
                    #{createdAt})
            """)
    int insert(KeyVersionRow row);

    @Update("""
            UPDATE key_version
            SET wrapped_material = NULL, public_material = NULL
            WHERE key_id = #{keyId}
            """)
    int clearMaterials(UUID keyId);
}
