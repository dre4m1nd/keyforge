package com.keyforge.web;

import java.sql.Connection;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final DataSource businessDataSource;
    private final DataSource auditDataSource;
    private final StringRedisTemplate redisTemplate;

    public HealthController(@Qualifier("businessDataSource") DataSource businessDataSource,
                            @Qualifier("auditDataSource") DataSource auditDataSource,
                            StringRedisTemplate redisTemplate) {
        this.businessDataSource = businessDataSource;
        this.auditDataSource = auditDataSource;
        this.redisTemplate = redisTemplate;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, String> checks = new LinkedHashMap<>();
        checks.put("businessDb", checkDatabase(businessDataSource));
        checks.put("auditDb", checkDatabase(auditDataSource));
        checks.put("redis", checkRedis());
        boolean up = checks.values().stream().allMatch("UP"::equals);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", up ? "UP" : "DOWN");
        body.put("checks", checks);
        body.put("version", "1.0.0");
        return body;
    }

    private static String checkDatabase(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(2);
            statement.execute("SELECT 1");
            return "UP";
        } catch (Exception e) {
            return "DOWN";
        }
    }

    private String checkRedis() {
        try (var connection = redisTemplate.getConnectionFactory().getConnection()) {
            String pong = connection.ping();
            return "PONG".equalsIgnoreCase(pong) ? "UP" : "DOWN";
        } catch (Exception e) {
            return "DOWN";
        }
    }
}
