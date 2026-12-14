package com.keyforge.common;

import java.util.UUID;

public record Actor(UUID id, String username, String role) {

    public static Actor system() {
        return new Actor(null, "system", "SYSTEM");
    }
}
