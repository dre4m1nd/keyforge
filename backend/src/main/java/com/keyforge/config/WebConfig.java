/**
 * Web MVC 配置：注册鉴权拦截器、公开路径与 CORS 策略。
 */
package com.keyforge.config;

import com.keyforge.security.DataPlaneAuthInterceptor;
import com.keyforge.security.MustChangePasswordInterceptor;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final MustChangePasswordInterceptor mustChangePasswordInterceptor;
    private final DataPlaneAuthInterceptor dataPlaneAuthInterceptor;
    private final List<String> corsOrigins;

    public WebConfig(MustChangePasswordInterceptor mustChangePasswordInterceptor,
                     DataPlaneAuthInterceptor dataPlaneAuthInterceptor,
                     KeyForgeProperties properties) {
        this.mustChangePasswordInterceptor = mustChangePasswordInterceptor;
        this.dataPlaneAuthInterceptor = dataPlaneAuthInterceptor;
        this.corsOrigins = properties.corsOrigins();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
                .addPathPatterns("/**")
                .excludePathPatterns("/health", "/error", "/api/v1/auth/login", "/auth/login",
                        "/api/v1/auth/register", "/auth/register",
                        "/api/v1/crypto/**", "/crypto/**",
                        "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html");
        registry.addInterceptor(mustChangePasswordInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/health", "/error", "/api/v1/auth/login", "/auth/login",
                        "/api/v1/auth/change-password", "/auth/change-password",
                        "/api/v1/auth/logout", "/auth/logout",
                        "/api/v1/auth/register", "/auth/register",
                        "/api/v1/crypto/**", "/crypto/**");
        registry.addInterceptor(dataPlaneAuthInterceptor)
                .addPathPatterns("/api/v1/crypto/**", "/crypto/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns(corsOrigins.toArray(String[]::new))
                .allowedMethods("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "X-Request-Id", "Accept")
                .exposedHeaders("X-Request-Id", "X-RateLimit-Limit", "X-RateLimit-Remaining",
                        "X-RateLimit-Reset", "Retry-After")
                .allowCredentials(false)
                .maxAge(3600);
    }
}
