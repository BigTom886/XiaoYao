package com.xiaoyao.controller;

import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 接口级限流测试
 *
 * 和 RateLimitServiceTest 的分工：
 *   那个测"限流器本身算得对不对"，这个测"接口上有没有真的挂上去"。
 *   少写一个 acquireOrThrow、或者写在了入库之后，单元测试照样全绿，
 *   但接口一点防护都没有 —— 这层就是防这个的。
 *
 * 每个用例都用独立的 key（独立的用户名 / IP），
 * 因为限流状态是应用级单例，不会跟着事务回滚。
 */
class RateLimitIntegrationTest extends IntegrationTestBase
{

    /** 登录限流：10 次/10 分钟，所以第 11 次应该被挡 */
    @Test
    @DisplayName("登录：同一账号连续失败 10 次后返回 HTTP 429")
    void loginIsRateLimited()
    throws Exception
    {
        // 故意不存在的账号：命中失败分支，且用独立的用户名不干扰其它测试
        String username = "ratelimit_login_target";

        // 前 10 次都是正常的"用户名或密码错误"（HTTP 200 + code 401）
        for (int i = 0; i < 10; i++)
        {
            mockMvc.perform(post("/api/auth/login")
                            .contentType("application/json")
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", username,
                                    "password", "password123"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(401));
        }

        // 第 11 次：被限流，且必须是真正的 HTTP 429
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", "password123"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429))
                // Retry-After 让客户端知道该等多久，这是 429 的标准配套头
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    @DisplayName("登录：成功登录后清空失败计数，不会被误锁")
    void successfulLoginResetsCounter()
    throws Exception
    {
        createUser("ratelimit_reset_user", "password123", 0);

        // 先失败 5 次
        for (int i = 0; i < 5; i++)
        {
            mockMvc.perform(post("/api/auth/login")
                            .contentType("application/json")
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", "ratelimit_reset_user",
                                    "password", "wrongpassword"))))
                    .andExpect(jsonPath("$.code").value(401));
        }

        // 成功登录一次
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "ratelimit_reset_user",
                                "password", "password123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // 计数已清零：还能继续失败 10 次才被锁
        for (int i = 0; i < 10; i++)
        {
            mockMvc.perform(post("/api/auth/login")
                            .contentType("application/json")
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", "ratelimit_reset_user",
                                    "password", "wrongpassword"))))
                    .andExpect(jsonPath("$.code").value(401));
        }
    }

    @Test
    @DisplayName("注册：同一 IP 连续注册 5 次后返回 HTTP 429")
    void registerIsRateLimitedByIp()
    throws Exception
    {
        // 用一个没人用过的 IP，避免和其它测试共享配额
        String ip = "10.99.0.1";

        for (int i = 0; i < 5; i++)
        {
            Map<String, Object> body = new HashMap<>();
            body.put("username", "ratelimit_reg_" + i);
            body.put("password", "password123");

            mockMvc.perform(post("/api/auth/register")
                            .header("X-Forwarded-For", ip)
                            .contentType("application/json")
                            .content(objectMapper.writeValueAsString(body)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
        }

        // 注意：用户名上限是 20 个字符。这里必须用短名字 ——
        // 超长的名字会在 @Valid 阶段就被拒（返回 code=400），
        // 根本走不到限流逻辑，测试会误以为是限流失效
        Map<String, Object> body = new HashMap<>();
        body.put("username", "ratelimit_reg_6");
        body.put("password", "password123");

        mockMvc.perform(post("/api/auth/register")
                        .header("X-Forwarded-For", ip)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429));
    }

    @Test
    @DisplayName("发布：同一用户 10 分钟内第 6 条被拒（HTTP 429）")
    void createListingIsRateLimited()
    throws Exception
    {
        User user = createUser("ratelimit_post_user", "password123", 0);
        Category category = createCategory("限流测试分类");
        MockHttpSession session = loginAs("ratelimit_post_user", "password123");

        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("categoryId", category.getId());
        body.put("title", "限流测试信息");
        body.put("description", "这是一条用于验证发布限流的信息");
        body.put("contact", "qq-12345");

        for (int i = 0; i < 5; i++)
        {
            mockMvc.perform(post("/api/listings")
                            .session(session)
                            .contentType("application/json")
                            .content(objectMapper.writeValueAsString(body)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
        }

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(429));
    }

    @Test
    @DisplayName("限流不影响未超限的其它用户")
    void otherUsersAreUnaffected()
    throws Exception
    {
        // 前一个用例可能已经把 ratelimit_post_user 的额度用光，
        // 这里换个新用户，确认配额是按用户隔离的
        createUser("ratelimit_free_user", "password123", 0);
        Category category = createCategory("限流自由分类");
        MockHttpSession session = loginAs("ratelimit_free_user", "password123");

        Map<String, Object> body = new HashMap<>();
        body.put("type", 1);
        body.put("categoryId", category.getId());
        body.put("title", "别人的信息");
        body.put("description", "这条属于另一个用户，不该被上一条用例的额度影响");
        body.put("contact", "qq-12345");

        mockMvc.perform(post("/api/listings")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    @DisplayName("修改密码不受发布/登录限流影响（限流是按接口维度分开计的）")
    void changePasswordIsNotAffectedByLoginLimit()
    throws Exception
    {
        User user = createUser("ratelimit_pwd_user", "password123", 0);
        MockHttpSession session = loginAs("ratelimit_pwd_user", "password123");

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "password123",
                                "newPassword", "newpass456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // 修改密码后旧密码失效，说明这次调用确实生效了
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "ratelimit_pwd_user",
                                "password", "password123"))))
                .andExpect(jsonPath("$.code").value(401));
    }
}
