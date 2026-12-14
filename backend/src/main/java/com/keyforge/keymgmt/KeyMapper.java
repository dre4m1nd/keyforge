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

    @Insert("""
            INSERT INTO crypto_key (id, name, type, algorithm, purposes, state, owner_id, active_version,
                                    created_at, updated_at)
            VALUES (#{id}, #{name}, #{type}, #{algorithm}, #{purposes}, #{state}, #{ownerId},
                    #{activeVersion}, #{createdAt}, #{updatedAt})
            """)
    int insert(KeyRow row);

    @Update("""
            UPDATE crypto_key
            SET state = #{state}, updated_at = #{now}
            WHERE id = #{id}
            """)
    int updateState(@Param("id") UUID id, @Param("state") String state, @Param("now") Instant now);

    List<KeyRow> pageAll(@Param("state") String state, @Param("type") String type,
                         @Param("limit") int limit, @Param("offset") long offset);

    long countAll(@Param("state") String state, @Param("type") String type);
}
