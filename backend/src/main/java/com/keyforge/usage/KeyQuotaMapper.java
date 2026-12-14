package com.keyforge.usage;

import java.time.Instant;
import java.util.UUID;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface KeyQuotaMapper {

    @Insert("""
            INSERT INTO key_quota (key_id, total_limit, window_limit, window_seconds, used_total,
                                   used_window, window_start, row_version)
            VALUES (#{keyId}, #{totalLimit}, #{windowLimit}, #{windowSeconds}, #{usedTotal},
                    #{usedWindow}, #{windowStart}, #{rowVersion})
            """)
    int insert(KeyQuotaRow row);

    @Select("SELECT * FROM key_quota WHERE key_id = #{keyId}")
    KeyQuotaRow find(UUID keyId);

    int consume(@Param("keyId") UUID keyId, @Param("now") Instant now);
}
