package com.xiaoyao.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.PermissionsPolicyHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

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
                // 安全响应头（tasks.md T078）
                // 这里把默认行为显式写出来，原因有二：
                //   1. Spring Security 的默认值会随版本变化，写出来才算"约定"，升级时不会悄悄变
                //   2. 默认之外还要补几个（Referrer-Policy、Permissions-Policy、CSP），
                //      这些不开就完全没有
                .headers(headers -> headers
                        // 禁止浏览器猜 MIME 类型。不开的话，用户上传的 .txt 里写满 HTML
                        // 也有可能被当成网页执行（历史上 IE 的嗅探漏洞就是这么来的）
                        .contentTypeOptions(Customizer.withDefaults())
                        // 禁止被 iframe 嵌套 → 防点击劫持（Clickjacking）：
                        // 攻击者把自己的页面套在中间，诱导用户点到我们页面上的"删除"按钮
                        .frameOptions(frame -> frame.deny())
                        // 跨站跳转时不带完整 URL。我们的 URL 里有 /api/listings/{id} 这种
                        // 无害信息，但将来若出现 token、手机号等敏感查询参数，
                        // 默认的 full referer 会把它泄露给第三方站点
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        // 关掉用不到的浏览器能力：摄像头、麦克风、定位。
                        // 一个交易集市不需要这些权限，关掉能缩小被滥用的面。
                        // 用 addHeaderWriter 而不是 permissionsPolicyHeader(...)：
                        // 后者是 Spring Security 6.3 才加的便捷方法，本项目锁在 6.2.8，
                        // 直接 new 写入器在各个版本上都可用
                        .addHeaderWriter(new PermissionsPolicyHeaderWriter(
                                "camera=(), microphone=(), geolocation=(), payment=()"))
                        // 内容安全策略：兜住 XSS 的最后一道防线。
                        // 即使某天有用户输入被漏转义进了页面，CSP 也会拦住外链脚本执行。
                        //   - script-src 'self'：只允许同源脚本，杜绝第三方 CDN 被投毒
                        //   - style-src 'self' 'unsafe-inline'：Element Plus 的组件会写行内样式，
                        //     这条放开的是 style，不是 script，对 XSS 防护影响很小
                        //   - img-src 'self' data:：图片只来自本站和 data URI（前端预览用）
                        //   - object-src 'none'：禁止 <object>/<embed>，这类标签常被用来绕过
                        //   - frame-ancestors 'none'：CSP 层的防嵌套，和 X-Frame-Options 双保险
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; "
                                        + "script-src 'self'; "
                                        + "style-src 'self' 'unsafe-inline'; "
                                        + "img-src 'self' data:; "
                                        + "font-src 'self' data:; "
                                        + "connect-src 'self'; "
                                        + "object-src 'none'; "
                                        + "base-uri 'self'; "
                                        + "form-action 'self'; "
                                        + "frame-ancestors 'none'")))
                // 配置 URL 访问规则
                .authorizeHttpRequests(auth -> auth
                        // 注册和登录接口允许匿名访问
                        .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                        // "我的信息"和"我的收藏"必须登录 —— 放在下面的 permitAll 之前，
                        // 因为 Spring Security 按顺序匹配，第一条命中即生效。
                        // 少了"我的收藏"这一条，它会被下面的 GET /api/listings/** permitAll
                        // 先命中，游客就能拿到别人的收藏列表。
                        .requestMatchers(HttpMethod.GET, "/api/listings/my", "/api/listings/favorites").authenticated()
                        // 浏览量计数端点是 POST —— POST 不在下面 GET 的 permitAll 范围内，
                        // 不显式放行的话会落到 anyRequest().authenticated()，
                        // 游客打开详情页直接 401，整个浏览功能就废了。
                        // Ant 路径里的 * 匹配恰好一个路径段：
                        //   /api/listings/*/view     → 匹配 /api/listings/123/view
                        //   /api/listings/*/favorite → 不匹配（不在这条规则里）
                        .requestMatchers(HttpMethod.POST, "/api/listings/*/view").permitAll()
                        // 浏览信息和分类的 GET 请求允许匿名访问
                        .requestMatchers(HttpMethod.GET, "/api/listings", "/api/listings/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categories").permitAll()
                        // 用户公开主页：只有昵称、注册时间、公开信息，游客也能看。
                        // 少了这一条，前端点发布者昵称会被 401 顶回来 ——
                        // 而"看卖家还卖过什么"恰恰是未登录用户判断是不是骗子时最需要的
                        .requestMatchers(HttpMethod.GET, "/api/users/**").permitAll()
                        // 静态图片资源允许匿名访问
                        .requestMatchers("/uploads/**").permitAll()
                        // API 文档（tasks.md T081）：Swagger UI 自己会去拉 /v3/api-docs，
                        // 这些请求不带登录态，必须放行，否则页面能打开但文档一直加载失败。
                        // 真正的开关在 springdoc.api-docs.enabled —— 关掉时这些路径直接 404，
                        // 所以这里放行不会在线上留下后门
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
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