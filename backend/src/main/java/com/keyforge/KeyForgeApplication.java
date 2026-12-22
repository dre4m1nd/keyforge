/**
 * KeyForge 后端应用启动入口。
 */
package com.keyforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class KeyForgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(KeyForgeApplication.class, args);
    }
}
