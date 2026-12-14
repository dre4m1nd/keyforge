package com.keyforge;

import com.keyforge.config.KeyForgeProperties;
import java.time.Duration;
import java.util.List;

public final class TestProperties {

    private TestProperties() {
    }

    public static KeyForgeProperties of(String masterKeyFile) {
        return new KeyForgeProperties(masterKeyFile, "admin", "", Duration.ofHours(2), 1048576, 4096,
                10, Duration.ofMinutes(15), true, 1000, 2000, 64, 10, 4096, 100,
                null, null, null, null, List.of("http://localhost:5173"));
    }
}
