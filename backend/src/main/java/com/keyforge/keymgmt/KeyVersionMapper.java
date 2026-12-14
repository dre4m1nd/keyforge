package com.keyforge.keymgmt;

import java.time.Instant;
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
    List<KeyVersionRow> listByKey(UUID keyId);

    @Select("SELECT COALESCE(MAX(version), 0) FROM key_version WHERE key_id = #{keyId}")
    int maxVersion(UUID keyId);

    @Insert("""
            INSERT INTO key_version (key_id, version, state, wrapped_material, wrap_nonce, wrap_alg,
                                     wrap_kek_version, public_material, created_at, activated_at)
            VALUES (#{keyId}, #{version}, #{state}, #{wrappedMaterial}, #{wrapNonce}, #{wrapAlg},
                    #{wrapKekVersion}, #{publicMaterial}, #{createdAt}, #{activatedAt})
            """)
    int insert(KeyVersionRow row);

    @Update("""
            UPDATE key_version SET state = 'DEPRECATED'
            WHERE key_id = #{keyId} AND state = 'ACTIVE' AND version <> #{version}
            """)
    int deprecateOtherActive(@Param("keyId") UUID keyId, @Param("version") int version);

    @Update("""
            UPDATE key_version SET state = 'ACTIVE', activated_at = #{now}
            WHERE key_id = #{keyId} AND version = #{version} AND state IN ('ACTIVE', 'DEPRECATED')
            """)
    int activate(@Param("keyId") UUID keyId, @Param("version") int version, @Param("now") Instant now);

    @Update("""
            UPDATE key_version SET state = 'RETIRED'
            WHERE key_id = #{keyId} AND state <> 'DESTROYED'
            """)
    int retireAll(UUID keyId);

    @Update("""
            UPDATE key_version
            SET state = 'DESTROYED', wrapped_material = NULL, wrap_nonce = NULL, public_material = NULL
            WHERE key_id = #{keyId}
            """)
    int destroyAll(UUID keyId);
}
