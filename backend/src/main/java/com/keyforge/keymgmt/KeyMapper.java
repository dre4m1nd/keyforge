package com.keyforge.keymgmt;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface KeyMapper {

    @Select("SELECT * FROM crypto_key WHERE id = #{id}")
    KeyRow findById(UUID id);

    @Select("SELECT * FROM crypto_key WHERE id = #{id} FOR UPDATE")
    KeyRow lockById(UUID id);

    @Select("SELECT * FROM crypto_key WHERE name = #{name}")
    KeyRow findByName(String name);

    @Insert("""
            INSERT INTO crypto_key (id, name, type, algorithm, purposes, state, owner_id, active_version,
                                    row_version, created_at, updated_at)
            VALUES (#{id}, #{name}, #{type}, #{algorithm}, #{purposes}, #{state}, #{ownerId},
                    #{activeVersion}, #{rowVersion}, #{createdAt}, #{updatedAt})
            """)
    int insert(KeyRow row);

    @Update("""
            UPDATE crypto_key
            SET state = #{state}, active_version = #{activeVersion}, row_version = row_version + 1,
                updated_at = #{now}
            WHERE id = #{id}
            """)
    int updateLifecycle(@Param("id") UUID id, @Param("state") String state,
                        @Param("activeVersion") int activeVersion, @Param("now") Instant now);

    List<KeyRow> pageAll(@Param("state") String state, @Param("type") String type,
                         @Param("limit") int limit, @Param("offset") long offset);

    long countAll(@Param("state") String state, @Param("type") String type);

    List<KeyRow> pageForPrincipal(@Param("principalId") UUID principalId, @Param("state") String state,
                                  @Param("type") String type, @Param("limit") int limit,
                                  @Param("offset") long offset);

    long countForPrincipal(@Param("principalId") UUID principalId, @Param("state") String state,
                           @Param("type") String type);
}
