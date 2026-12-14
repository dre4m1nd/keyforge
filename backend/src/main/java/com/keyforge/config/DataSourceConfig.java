package com.keyforge.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@EnableConfigurationProperties(KeyForgeProperties.class)
public class DataSourceConfig {

    @Bean(name = "businessDataSource")
    @Primary
    public HikariDataSource businessDataSource(KeyForgeProperties properties) {
        return dataSource("keyforge-business", properties.businessDb(), 10);
    }

    @Bean(name = "auditDataSource")
    public HikariDataSource auditDataSource(KeyForgeProperties properties) {
        return dataSource("keyforge-audit", properties.auditDb(), 4);
    }

    @Bean
    @Primary
    public PlatformTransactionManager transactionManager(
            @Qualifier("businessDataSource") HikariDataSource businessDataSource) {
        return new DataSourceTransactionManager(businessDataSource);
    }

    @Bean(name = "auditTransactionManager")
    public PlatformTransactionManager auditTransactionManager(
            @Qualifier("auditDataSource") HikariDataSource auditDataSource) {
        return new DataSourceTransactionManager(auditDataSource);
    }

    @Bean(name = "businessFlyway")
    public Flyway businessFlyway(KeyForgeProperties properties) {
        Flyway flyway = Flyway.configure()
                .dataSource(properties.migration().url(), properties.migration().username(),
                        properties.migration().password())
                .locations("classpath:db/migration/keyforge")
                .load();
        flyway.migrate();
        return flyway;
    }

    @Bean(name = "auditFlyway")
    public Flyway auditFlyway(KeyForgeProperties properties) {
        Flyway flyway = Flyway.configure()
                .dataSource(properties.auditMigration().url(), properties.auditMigration().username(),
                        properties.auditMigration().password())
                .locations("classpath:db/migration/audit")
                .load();
        flyway.migrate();
        return flyway;
    }

    private static HikariDataSource dataSource(String poolName, KeyForgeProperties.Db db, int poolSize) {
        HikariConfig config = new HikariConfig();
        config.setPoolName(poolName);
        config.setJdbcUrl(db.url());
        config.setUsername(db.username());
        config.setPassword(db.password());
        config.setMaximumPoolSize(poolSize);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(3000);
        config.setValidationTimeout(1000);
        return new HikariDataSource(config);
    }
}
