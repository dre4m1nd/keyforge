package com.keyforge.config;

import com.keyforge.auth.MustChangePasswordInterceptor;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final MustChangePasswordInterceptor mustChangePasswordInterceptor;
    private final List<String> corsOrigins;

    public WebConfig(MustChangePasswordInterceptor mustChangePasswordInterceptor,
                     KeyForgeProperties properties) {
        this.mustChangePasswordInterceptor = mustChangePasswordInterceptor;
        this.corsOrigins = properties.corsOrigins();
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
                .addPathPatterns("/**")
                .excludePathPatterns("/health", "/error", "/api/v1/auth/login", "/auth/login",
                        "/api/v1/auth/register", "/auth/register",
                        "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html");
        registry.addInterceptor(mustChangePasswordInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/health", "/error", "/api/v1/auth/login", "/auth/login",
                        "/api/v1/auth/change-password", "/auth/change-password",
                        "/api/v1/auth/logout", "/auth/logout",
                        "/api/v1/auth/register", "/auth/register");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(corsOrigins.toArray(String[]::new))
                .allowedMethods("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "X-Request-Id", "Accept")
                .exposedHeaders("X-Request-Id", "X-RateLimit-Limit", "X-RateLimit-Remaining",
                        "X-RateLimit-Reset", "Retry-After")
                .allowCredentials(false)
                .maxAge(3600);
    }
}
