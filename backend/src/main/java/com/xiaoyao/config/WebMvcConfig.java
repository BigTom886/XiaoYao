package com.xiaoyao.config;

import com.xiaoyao.util.UploadPaths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.util.Arrays;

// @Configuration：Spring 注解，标识这是一个配置类
@Configuration
public class WebMvcConfig implements WebMvcConfigurer
{

    /**
     * 允许跨域的来源，逗号分隔。
     *
     * 默认值只服务本地开发（Vite 5173）。生产环境走 Nginx 同源反代时
     * 前后端同源，压根不触发 CORS，把 application-prod.yml 里的
     * app.cors.allowed-origins 留空即可 —— 留空时下面的方法直接返回，不注册任何规则。
     */
    @Value("${app.cors.allowed-origins:http://localhost:5173}")
    private String allowedOrigins;

    /**
     * 跨域配置：允许前端开发服务器（Vite 默认端口 5173）访问后端 API
     *
     * 生产环境如果是 Nginx 同源反代（页面和 /api 走同一个域名/端口），
     * CORS 不参与请求，保持为空即可。
     */
    // @Override：JDK 注解，标识重写父接口/父类的方法（不强制加但建议加，编译器会校验方法签名）
    @Override
    public void addCorsMappings(CorsRegistry registry)
    {
        String[] origins = Arrays.stream(allowedOrigins.split(","))
            .map(String::trim)
            .filter(origin -> !origin.isEmpty())
            .toArray(String[]::new);

        // 没配置来源 = 不做跨域放行（同源部署的正确状态）
        if (origins.length == 0)
        {
            return;
        }

        registry.addMapping("/api/**")
            // 允许来源：由配置提供，避免把生产域名写死在代码里
            .allowedOrigins(origins)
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
     *
     * <p>⚠️ 这里必须用 {@link UploadPaths} 而不是 {@code System.getProperty("user.dir")}：
     * user.dir 是进程的当前工作目录，从 IDE 启动时是项目根目录，
     * 而图片其实在 backend/uploads/ 下 —— 两者对不上，页面就全是破图。
     * 详见 {@link UploadPaths} 的类注释。
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry)
    {
        Path uploadsRoot = UploadPaths.uploadsRoot();
        // 结尾的 "/" 不能省：Spring 靠它判断这是"目录"，
        // 少了它会把 uploads 当成一个文件，拼接相对路径时直接错位一级
        registry.addResourceHandler("/uploads/**")
            .addResourceLocations("file:" + uploadsRoot.toAbsolutePath() + "/");
    }
}
