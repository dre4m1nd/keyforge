/**
 * 数据源、事务管理器与 Flyway 数据库迁移配置。
 */
package com.keyforge.config;

import org.flywaydb.core.Flyway;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Primary;
import org.springframework.core.Ordered;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import com.keyforge.config.properties.KeyForgeProperties;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

@Configuration
@EnableConfigurationProperties(KeyForgeProperties.class)
@EnableAspectJAutoProxy(proxyTargetClass = true)
@EnableTransactionManagement(order = Ordered.LOWEST_PRECEDENCE - 100)
public class DataSourceConfig {

    @Bean
    @Primary
    public HikariDataSource businessDataSource(KeyForgeProperties properties) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("keyforge");
        config.setJdbcUrl(properties.businessDb().url());
        config.setUsername(properties.businessDb().username());
        config.setPassword(properties.businessDb().password());
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(3000);
        config.setValidationTimeout(1000);
        return new HikariDataSource(config);
    }

    @Bean
    @Primary
    public PlatformTransactionManager transactionManager(HikariDataSource businessDataSource) {
        return new DataSourceTransactionManager(businessDataSource);
    }

    @Bean
    public Flyway flyway(KeyForgeProperties properties) {
        Flyway flyway = Flyway.configure()
                .dataSource(properties.migration().url(), properties.migration().username(),
                        properties.migration().password())
                .locations("classpath:db/migration/keyforge")
                .load();
        flyway.migrate();
        return flyway;
    }
}
