package com.xiaoyao.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// @Configuration：Spring 注解，标识这是一个配置类
@Configuration
public class WebMvcConfig implements WebMvcConfigurer
{

    /**
     * 跨域配置：允许前端开发服务器（Vite 默认端口 5173）访问后端 API
     * 生产环境部署到同域名时可去掉此配置
     */
    // @Override：JDK 注解，标识重写父接口/父类的方法（不强制加但建议加，编译器会校验方法签名）
    @Override
    public void addCorsMappings(CorsRegistry registry)
    {
        registry.addMapping("/api/**")
            // 允许来源：前端开发服务器地址
            .allowedOrigins("http://localhost:5173")
            // 允许的 HTTP 方法
            .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
            // 允许所有请求头
            .allowedHeaders("*")
            // 允许携带 Cookie（Session 认证必需）
            .allowCredentials(true)
            // 预检请求缓存时间（秒），减少 OPTIONS 请求
            .maxAge(3600);
    }

    /**
     * 静态资源映射：把 URL 路径 /uploads/** 映射到本地文件系统的 uploads 目录
     * 这样浏览器访问 http://localhost:8080/uploads/xxx.jpg 就能读到本地图片
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry)
    {
        registry.addResourceHandler("/uploads/**")
            .addResourceLocations("file:" + System.getProperty("user.dir") + "/uploads/");
    }
}
