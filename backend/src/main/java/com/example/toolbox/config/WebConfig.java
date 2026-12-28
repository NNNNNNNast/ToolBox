package com.example.toolbox.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    /**
     * API 跨域放开到所有来源（不带 Cookie 凭证）。
     * 原因：站点前面有 Nginx 终止 TLS，Tomcat 侧看到的 scheme 是 http，
     * 而浏览器对同源 POST 也会带 Origin: https://域名，Spring 会判成跨域请求；
     * 一旦来源不在白名单就直接返回 403 "Invalid CORS request"。
     * 接口本身无 Cookie 鉴权（删除靠随机令牌），放开来源不引入凭证类风险。
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }

    /**
     * 带内容 hash 的 JS/CSS 可长缓存；
     * index.html 由下面的过滤器强制 no-store，避免每次重新构建后浏览器拿旧入口引用已删除的 hash。
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(365, java.util.concurrent.TimeUnit.DAYS));
    }

    /**
     * 对 HTML 入口（/、/tool/**、/category/**、/index.html）禁用缓存。
     * 这样每次构建后浏览器都会重新拉取 index.html，拿到新的资源 hash。
     */
    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> noCacheHtmlFilter() {
        FilterRegistrationBean<OncePerRequestFilter> bean = new FilterRegistrationBean<>();
        bean.setFilter(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                            FilterChain filterChain) throws ServletException, IOException {
                String path = request.getRequestURI();
                boolean htmlEntry = "/".equals(path) || "/index.html".equals(path)
                        || path.startsWith("/tool/") || path.startsWith("/category/")
                        || "/voice".equals(path) || path.startsWith("/games") || "/arcade".equals(path);
                if (htmlEntry) {
                    response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
                    response.setHeader("Pragma", "no-cache");
                    response.setHeader("Expires", "0");
                }
                filterChain.doFilter(request, response);
            }
        });
        bean.addUrlPatterns("/*");
        return bean;
    }
}
