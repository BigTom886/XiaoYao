package com.xiaoyao.controller;

import com.xiaoyao.dto.ChangePasswordRequest;
import com.xiaoyao.dto.LoginRequest;
import com.xiaoyao.dto.RegisterRequest;
import com.xiaoyao.entity.User;
import com.xiaoyao.service.RateLimitService;
import com.xiaoyao.service.UserService;
import com.xiaoyao.util.ClientIpResolver;
import com.xiaoyao.vo.Result;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

/**
 * 认证接口：注册、登录、登出、当前用户信息
 *
 * 登录方式：Session 认证
 *   - 登录成功后把 SecurityContext 存进 HttpSession
 *   - 浏览器每次请求带上 JSESSIONID Cookie，服务端还原用户身份
 *   - 前端配合 axios withCredentials: true 才能自动携带 Cookie
 *
 * 登出：/api/auth/logout 由 Spring Security 的 LogoutFilter 直接处理
 *   （见 SecurityConfig 里的 .logout(...) 配置），不需要 Controller 编写代码
 */
@RestController
// @Tag：OpenAPI 文档里的分组名
@Tag(name = "认证", description = "注册、登录、登出")
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController
{

    private final UserService userService;
    private final RateLimitService rateLimitService;

    /**
     * 注册接口：同一 IP 每小时最多 5 次
     *
     * 为什么按 IP 而不是按用户名：
     *   注册时用户名是攻击者自己随便填的，按用户名限流等于没限 ——
     *   换个名字就能继续刷。IP 才是这个接口唯一稳定的维度。
     */
    private static final int REGISTER_LIMIT = 5;
    private static final Duration REGISTER_WINDOW = Duration.ofHours(1);

    /**
     * 登录接口：同一账号 10 分钟内最多 10 次尝试
     *
     * 成功登录会清空计数，所以正常用户偶尔手滑输错几次不会累积到被锁。
     * 真正被挡的是"拿字典反复试同一个账号"这种行为。
     */
    private static final int LOGIN_LIMIT = 10;
    private static final Duration LOGIN_WINDOW = Duration.ofMinutes(10);

    /**
     * 注册
     * 成功后不自动登录（前端需要跳转登录页再次登录，这样能让用户"确认密码"）
     */
    // @PostMapping：映射 HTTP POST 请求
    @PostMapping("/register")
    public Result<User> register(
            // @Valid：Jakarta 校验注解，触发 DTO 上的 @NotBlank/@Size/@Pattern 等校验
            // 校验失败会抛 MethodArgumentNotValidException，被 GlobalExceptionHandler 统一处理
            // @RequestBody：把 HTTP 请求体的 JSON 反序列化为 Java 对象
            @Valid @RequestBody RegisterRequest req,
            HttpServletRequest request)
    {
        // 限流放在最前面：被挡住时不值得再花一次 BCrypt 的时间和一次数据库写入
        rateLimitService.acquireOrThrow(
                "register:" + clientIp(request),
                REGISTER_LIMIT,
                REGISTER_WINDOW,
                "注册过于频繁，请稍后再试");

        User user = userService.register(req);
        return Result.success("注册成功", user);
    }

    /**
     * 登录
     * 关键步骤：
     *   1. 通过 UserService 校验用户名 + 密码
     *   2. 构造 Authentication 对象（含用户权限），塞进 SecurityContext
     *   3. 显式把 SecurityContext 保存到 Session（Spring Security 6 不再自动保存）
     *
     * @param request Spring 会自动注入 HttpServletRequest，用来拿 Session
     */
    @PostMapping("/login")
    public Result<User> login(@Valid @RequestBody LoginRequest req, HttpServletRequest request)
    {
        // 按"账号"限流，而不是按 IP：一个宿舍/一个网吧可能共用一个出口 IP，
        // 按 IP 限流会把无辜的人一起锁掉，而攻击者换 IP 的成本并不高。
        // 账号是攻击者绕不开的目标，按它计次才真正拖慢撞库。
        String limitKey = "login:" + req.getUsername().toLowerCase();
        rateLimitService.acquireOrThrow(
                limitKey, LOGIN_LIMIT, LOGIN_WINDOW, "登录尝试过于频繁，请 10 分钟后再试");

        User user = userService.login(req.getUsername(), req.getPassword());
        if (user == null)
        {
            // 统一提示"用户名或密码错误"，不告诉攻击者具体是哪个错了（防用户名枚举）
            return Result.error(401, "用户名或密码错误");
        }

        // 登录成功：清掉失败计数，正常用户不受影响
        rateLimitService.reset(limitKey);

        // ——— 构造 Spring Security 的 Authentication ———
        // SimpleGrantedAuthority：Spring Security 的权限标识，命名约定必须以 "ROLE_" 开头
        //   .hasRole("ADMIN") 实际检查的就是权限名 "ROLE_ADMIN"
        List<SimpleGrantedAuthority> authorities = List.of(
                new SimpleGrantedAuthority(user.getRole() != null && user.getRole() == 1
                        ? "ROLE_ADMIN"
                        : "ROLE_USER"));

        // UsernamePasswordAuthenticationToken：Spring Security 内置的一种 Authentication 实现
        // 三参构造：principal（身份主体）、credentials（凭证，已认证后应设为 null）、authorities（权限）
        // 使用这个三参构造会自动把 authenticated 标记为 true
        Authentication auth = new UsernamePasswordAuthenticationToken(
                user.getUsername(), null, authorities);

        // 把 Authentication 塞进 SecurityContext（同一线程内的安全上下文）
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);

        // 关键：显式保存到 Session
        //   Spring Security 6 移除了"自动把 SecurityContext 保存到 Session"的行为
        //   必须使用 SPRING_SECURITY_CONTEXT_KEY 这个约定 Key 存进去，下次请求过滤器才能还原
        // getSession(true)：不存在则创建；只有登录成功后才创建 Session，避免匿名请求也生成
        HttpSession session = request.getSession(true);
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);

        return Result.success("登录成功", user);
    }

    /**
     * 获取当前登录用户信息
     * 前端每次刷新页面都调它，用来还原登录状态
     *
     * @param authentication Spring Security 自动注入的当前 Authentication 对象
     *                       未登录时为 null（虽然 SecurityConfig 里此路径已经 authenticated()，
     *                       但保留 null 判断作为防御）
     */
    @GetMapping("/me")
    public Result<User> me(Authentication authentication)
    {
        if (authentication == null || !authentication.isAuthenticated())
        {
            return Result.error(401, "未登录");
        }
        // authentication.getName()：拿到 principal 的名字（登录时我们塞的是 username）
        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在");
        }
        // 抹密码
        user.setPassword(null);
        return Result.success(user);
    }

    /**
     * 修改密码
     * 访问: PUT /api/auth/password，需登录
     *
     * 为什么用 PUT 而不是 POST：
     *   语义上这是"替换当前用户的密码这一资源"，而且重复执行同样的请求结果一致
     *   （第二次会因为"新旧相同"被拒，这本身也是一种幂等的表达）。
     *
     * 成功后**不会**强制登出：本项目的 Session 没有做集中管理，
     * 踢掉所有会话需要引入 Spring Session 之类的基础设施。详见 UserService.changePassword 的说明。
     */
    @PutMapping("/password")
    public Result<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest req,
            Authentication authentication)
    {
        if (authentication == null || !authentication.isAuthenticated())
        {
            return Result.error(401, "未登录");
        }

        User user = userService.findByUsername(authentication.getName());
        if (user == null)
        {
            return Result.error(401, "用户不存在或已被删除");
        }

        userService.changePassword(user.getId(), req.getOldPassword(), req.getNewPassword());
        return Result.success("密码已修改", null);
    }

    /**
     * 取客户端 IP
     *
     * 实现搬到了 {@link com.xiaoyao.util.ClientIpResolver} ——
     * 注册限流和浏览量限流必须用同一套取 IP 逻辑，各写一份迟早会漂移。
     */
    private String clientIp(HttpServletRequest request)
    {
        return ClientIpResolver.clientIp(request);
    }
}
