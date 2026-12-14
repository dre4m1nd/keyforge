package com.keyforge.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

@Configuration
@MapperScan(
        basePackages = {"com.keyforge.auth", "com.keyforge.admin", "com.keyforge.keymgmt", "com.keyforge.usage",
                "com.keyforge.auditoutbox"},
        sqlSessionFactoryRef = "sqlSessionFactory")
public class BusinessPersistenceConfig {

    @Bean(name = "sqlSessionFactory")
    @Primary
    public SqlSessionFactory businessSqlSessionFactory(
            @Qualifier("businessDataSource") DataSource dataSource) throws Exception {
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPlugins(mybatisPlusInterceptor());
        factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                .getResources("classpath:mapper/keymgmt/*.xml"));
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        registerTypeHandlers(configuration);
        factory.setConfiguration(configuration);
        return factory.getObject();
    }

    private static void registerTypeHandlers(org.apache.ibatis.session.Configuration configuration) {
        UuidTypeHandler uuid = new UuidTypeHandler();
        configuration.getTypeHandlerRegistry().register(java.util.UUID.class, uuid);
        configuration.getTypeHandlerRegistry().register(java.util.UUID.class,
                org.apache.ibatis.type.JdbcType.OTHER, uuid);
    }

    @Bean(name = "mybatisPlusInterceptor")
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.POSTGRE_SQL);
        pagination.setMaxLimit(200L);
        interceptor.addInnerInterceptor(pagination);
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        return interceptor;
    }

    @Configuration
    @MapperScan(basePackages = "com.keyforge.audit", sqlSessionFactoryRef = "auditSqlSessionFactory")
    static class AuditPersistenceConfig {

        @Bean(name = "auditSqlSessionFactory")
        public SqlSessionFactory auditSqlSessionFactory(
                @Qualifier("auditDataSource") DataSource dataSource) throws Exception {
            SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
            factory.setDataSource(dataSource);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                    .getResources("classpath:mapper/audit/*.xml"));
            org.apache.ibatis.session.Configuration configuration =
                    new org.apache.ibatis.session.Configuration();
            configuration.setMapUnderscoreToCamelCase(true);
            registerTypeHandlers(configuration);
            factory.setConfiguration(configuration);
            return factory.getObject();
        }
    }
}
