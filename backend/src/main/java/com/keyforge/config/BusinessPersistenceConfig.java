/**
 * MyBatis 持久层配置：SqlSessionFactory、Mapper 扫描与 XML 映射位置。
 */
package com.keyforge.config;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.keyforge.config.handler.UuidTypeHandler;

import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

@Configuration
@MapperScan(basePackages = "com.keyforge.mapper", sqlSessionFactoryRef = "sqlSessionFactory")
public class BusinessPersistenceConfig {

    @Bean(name = "sqlSessionFactory")
    @Primary
    public SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                .getResources("classpath:mapper/*.xml"));
        com.baomidou.mybatisplus.core.MybatisConfiguration configuration =
                new com.baomidou.mybatisplus.core.MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        UuidTypeHandler uuid = new UuidTypeHandler();
        configuration.getTypeHandlerRegistry().register(java.util.UUID.class, uuid);
        configuration.getTypeHandlerRegistry().register(java.util.UUID.class,
                org.apache.ibatis.type.JdbcType.OTHER, uuid);
        factory.setConfiguration(configuration);
        return factory.getObject();
    }
}
