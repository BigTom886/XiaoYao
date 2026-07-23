package com.xiaoyao.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

// @Configuration：Spring 注解，标识这是一个配置类
@Configuration
// @EnableWebSecurity：Spring Security 注解，启用 Web 安全功能，激活整套认证授权过滤器链
@EnableWebSecurity
public class SecurityConfig
{

    /**
     * 密码编码器：使用 BCrypt 算法对密码进行单向加密 注册用户时用它加密原始密码后存数据库；登录时用它比对用户输入与数据库中的哈希值
     */
    // @Bean：Spring 注解，把方法返回的对象交由 Spring 容器管理
    @Bean
    public PasswordEncoder passwordEncoder()
    {
        return new BCryptPasswordEncoder();
    }

    /**
     * 安全过滤器链：定义哪些请求需要登录、哪些公开访问、登出处理等
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception
    {
        http
                // 关闭 CSRF：本项目使用 session + 前后端分离，不使用表单 POST 提交，故可关闭
                .csrf(AbstractHttpConfigurer::disable)
                // 配置 URL 访问规则
                .authorizeHttpRequests(auth -> auth
                        // 注册和登录接口允许匿名访问
                        .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                        // "我的信息"必须登录 —— 放在下面的 permitAll 之前，
                        // 因为 Spring Security 按顺序匹配，第一条命中即生效
                        .requestMatchers(HttpMethod.GET, "/api/listings/my").authenticated()
                        // 浏览信息和分类的 GET 请求允许匿名访问
                        .requestMatchers(HttpMethod.GET, "/api/listings", "/api/listings/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categories").permitAll()
                        // 静态图片资源允许匿名访问
                        .requestMatchers("/uploads/**").permitAll()
                        // 管理后台接口需要 ADMIN 角色
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // 其余所有接口都需要登录
                        .anyRequest().authenticated())
                // 关闭默认的表单登录页面（前端自己渲染登录页）
                .formLogin(AbstractHttpConfigurer::disable)
                // 关闭 HTTP Basic 弹窗认证
                .httpBasic(AbstractHttpConfigurer::disable)
                // 配置登出
                // 关键点：登出必须返回和其他接口一致的 Result JSON 结构 { code, message, data }
                //        否则前端 axios 响应拦截器读到空 body，会把 data.code 当作 undefined，
                //        误判为"业务失败"并弹出"请求失败"提示（虽然登出实际已成功）
                .logout(logout -> logout.logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((request, response, authentication) ->
                        {
                            response.setStatus(HttpServletResponse.SC_OK);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":200,\"message\":\"登出成功\",\"data\":null}");
                        })
                        .invalidateHttpSession(true).deleteCookies("JSESSIONID"))
                // 配置匿名请求/权限不足的处理器：默认会返回 403 HTML 页面
                // 前后端分离项目里我们希望返回 JSON 格式的 401/403，让前端能统一处理
                .exceptionHandling(ex -> ex
                        // authenticationEntryPoint：处理"未认证访问受保护资源"（应返回 401）
                        .authenticationEntryPoint((request, response, authException) ->
                        {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":401,\"message\":\"未登录或登录已过期\",\"data\":null}");
                        })
                        // accessDeniedHandler：处理"已认证但权限不足"（应返回 403）
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                        {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":403,\"message\":\"没有权限执行此操作\",\"data\":null}");
                        }));

        return http.build();
    }
}

/*
 * 
 * Lambda 表达式的标准语法由三部分组成： (参数列表) -> { 方法体 } 点点点链式调用的方式，配置 Spring Security
 * 的各种功能。每个方法都返回一个配置对象，可以继续调用其他方法进行配置。 1. 原理：每个方法都返回自己（或同类对象） 普通方法长这样：
 * 
 * http.csrf(...); // 返回 void，调用完就结束 http.formLogin(...); http.httpBasic(...); 而
 * Spring Security 的 HttpSecurity 把每个方法都设计成 返回 this（即 HttpSecurity 自己）：
 * 
 * public HttpSecurity csrf(...) { // ...配置... return this; // ← 关键：把自己返回去 }
 * 于是就能"接着"再调下一个方法：
 * 
 * http.csrf(...).authorizeHttpRequests(...).formLogin(...).logout(...); 为了好看，每个
 * .xxx(...) 换一行，就变成了你看到的样子：
 * 
 * http .csrf(...) .authorizeHttpRequests(...) .formLogin(...) .httpBasic(...)
 * .logout(...); 💡 这种"一个对象一路调到底"的写法叫 Fluent API（流式 API），常见于
 * StringBuilder、Stream、Lombok 的 @Builder、MyBatis-Plus 的 QueryWrapper 等。
 */