package com.xiaoyao.controller;

import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AuthController 集成测试
 *
 * 覆盖注册、登录、登出、以及"未认证访问受保护端点返回 401"这条安全链路。
 */
class AuthControllerTest extends IntegrationTestBase
{

    private Map<String, Object> body(String username, String password, String nickname)
    {
        Map<String, Object> map = new HashMap<>();
        map.put("username", username);
        map.put("password", password);
        map.put("nickname", nickname);
        map.put("contact", "qq-88888");
        return map;
    }

    /* ============ 注册 ============ */

    @Test
    @DisplayName("POST /api/auth/register：注册成功")
    void registerSucceeds()
    throws Exception
    {
        // 注册接口按 IP 限流（5 次/小时）。测试全部来自 127.0.0.1，
        // 不显式指定一个独立 IP 的话，几个测试加起来就会撞上限额
        mockMvc.perform(post("/api/auth/register")
                        .header("X-Forwarded-For", "10.1.0.1")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body("newcomer", "password123", "新玩家"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("注册成功"))
                .andExpect(jsonPath("$.data.username").value("newcomer"))
                .andExpect(jsonPath("$.data.nickname").value("新玩家"))
                .andExpect(jsonPath("$.data.role").value(0))
                // 密码绝不能出现在响应里
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/auth/register：用户名重复返回 code=400")
    void registerRejectsDuplicateUsername()
    throws Exception
    {
        createUser("dupuser", "password123", 0);

        mockMvc.perform(post("/api/auth/register")
                        .header("X-Forwarded-For", "10.1.0.2")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body("dupuser", "password123", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("已被占用")));
    }

    @Test
    @DisplayName("POST /api/auth/register：密码不满足复杂度返回 code=400")
    void registerRejectsWeakPassword()
    throws Exception
    {
        mockMvc.perform(post("/api/auth/register")
                        .header("X-Forwarded-For", "10.1.0.3")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body("weakpw", "12345678", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("POST /api/auth/register：用户名为空返回 code=400")
    void registerRejectsBlankUsername()
    throws Exception
    {
        mockMvc.perform(post("/api/auth/register")
                        .header("X-Forwarded-For", "10.1.0.4")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(body("", "password123", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    /* ============ 登录 ============ */

    @Test
    @DisplayName("POST /api/auth/login：登录成功并建立会话")
    void loginSucceeds()
    throws Exception
    {
        createUser("loginuser", "password123", 0);

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "loginuser",
                                "password", "password123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("登录成功"))
                .andExpect(jsonPath("$.data.username").value("loginuser"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/auth/login：密码错误返回 code=401")
    void loginFailsWithWrongPassword()
    throws Exception
    {
        createUser("loginuser2", "password123", 0);

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "loginuser2",
                                "password", "wrongpassword"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("POST /api/auth/login：用户不存在返回 code=401，且不区分用户名错还是密码错")
    void loginFailsWhenUserMissing()
    throws Exception
    {
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "ghost",
                                "password", "password123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("用户名或密码错误"));
    }

    @Test
    @DisplayName("GET /api/auth/me：携带会话时返回当前用户")
    void meReturnsCurrentUser()
    throws Exception
    {
        createUser("meuser", "password123", 0);
        MockHttpSession session = loginAs("meuser", "password123");

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value("meuser"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/auth/me：未登录时返回 HTTP 401")
    void meRequiresAuthentication()
    throws Exception
    {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    /* ============ 登出 ============ */

    @Test
    @DisplayName("POST /api/auth/logout：登出成功并销毁会话")
    void logoutSucceeds()
    throws Exception
    {
        createUser("logoutuser", "password123", 0);
        MockHttpSession session = loginAs("logoutuser", "password123");

        mockMvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("登出成功"));

        // 登出后会话失效，再访问受保护端点应返回 401
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    /* ============ 受保护端点 ============ */

    @Test
    @DisplayName("未登录访问 POST /api/listings 返回 HTTP 401（JSON 格式而非 HTML）")
    void protectedEndpointReturnsJson401()
    throws Exception
    {
        mockMvc.perform(post("/api/listings")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("未登录或登录已过期"));
    }

    @Test
    @DisplayName("登录后同一 Session 可正常访问受保护端点")
    void sessionGrantsAccessToProtectedEndpoint()
    throws Exception
    {
        User user = createUser("sessionuser", "password123", 0);
        MockHttpSession session = loginAs("sessionuser", "password123");

        assertNotNull(session);

        // 用同一个会话访问 /api/auth/me 应成功
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("sessionuser"));
    }

    @Test
    @DisplayName("登录失败时不会创建会话")
    void failedLoginCreatesNoSession()
    throws Exception
    {
        createUser("nosessionuser", "password123", 0);

        var result = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "nosessionuser",
                                "password", "wrongpassword"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401))
                .andReturn();

        assertNull(result.getRequest().getSession(false), "登录失败不应产生会话");
    }

    /* ============ 修改密码 ============ */

    @Test
    @DisplayName("PUT /api/auth/password：未登录时返回 HTTP 401")
    void changePasswordRequiresAuthentication()
    throws Exception
    {
        mockMvc.perform(put("/api/auth/password")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "password123",
                                "newPassword", "newpass456"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("PUT /api/auth/password：登录后修改成功，新密码可登录")
    void changePasswordSucceeds()
    throws Exception
    {
        createUser("chpwd_user", "password123", 0);
        MockHttpSession session = loginAs("chpwd_user", "password123");

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "password123",
                                "newPassword", "newpass456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("密码已修改"));

        // 用新密码重新登录
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "chpwd_user",
                                "password", "newpass456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    @DisplayName("PUT /api/auth/password：原密码错误时返回 code=400")
    void changePasswordRejectsWrongOldPassword()
    throws Exception
    {
        createUser("chpwd_wrong", "password123", 0);
        MockHttpSession session = loginAs("chpwd_wrong", "password123");

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "notmypassword",
                                "newPassword", "newpass456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("原密码不正确"));
    }

    @Test
    @DisplayName("PUT /api/auth/password：新密码不满足复杂度时返回 code=400")
    void changePasswordRejectsWeakNewPassword()
    throws Exception
    {
        createUser("chpwd_weak", "password123", 0);
        MockHttpSession session = loginAs("chpwd_weak", "password123");

        mockMvc.perform(put("/api/auth/password")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "password123",
                                "newPassword", "12345678"))))   // 纯数字，缺字母
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }
}
