package com.keyforge.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
@EnableConfigurationProperties(KeyForgeProperties.class)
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
