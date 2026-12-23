/**
 * 单元测试用 KeyForgeProperties 构造工具。
 */
package com.keyforge;

import java.time.Duration;
import java.util.List;

import com.keyforge.config.properties.KeyForgeProperties;

public final class TestProperties {

    private TestProperties() {
    }

    public static KeyForgeProperties of(String masterKeyFile) {
        return new KeyForgeProperties(masterKeyFile, "admin", "", Duration.ofHours(2), 1048576, 4096,
                10, Duration.ofMinutes(15), null, null, List.of("http://localhost:5173"),
                null, null, null, null, 20000, 1000, 1000, 20, 5);
    }
}
