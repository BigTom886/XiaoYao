package com.xiaoyao.controller;

import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理后台 - 用户管理接口集成测试
 *
 * 覆盖：权限边界（未登录 401 / 非管理员 403）、分页与筛选、
 * 启用禁用对登录的影响、管理员重置密码、以及自我保护规则。
 */
class AdminUserControllerTest extends IntegrationTestBase
{

    private static final String ADMIN_PASSWORD = "admin123";

    /**
     * 创建一个管理员并登录，返回携带认证信息的会话
     */
    private MockHttpSession loginAsAdmin()
    throws Exception
    {
        createUser("um_admin", ADMIN_PASSWORD, 1);
        return loginAs("um_admin", ADMIN_PASSWORD);
    }

    /* ============ 权限边界 ============ */

    @Test
    @DisplayName("GET /api/admin/users：未登录返回 HTTP 401")
    void listUsersRequiresAuthentication()
    throws Exception
    {
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("GET /api/admin/users：普通用户返回 HTTP 403")
    void listUsersRequiresAdminRole()
    throws Exception
    {
        createUser("um_normal", "password123", 0);
        MockHttpSession session = loginAs("um_normal", "password123");

        mockMvc.perform(get("/api/admin/users").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /* ============ 列表与筛选 ============ */

    @Test
    @DisplayName("GET /api/admin/users：分页返回用户，且不泄露密码")
    void listUsersReturnsPageWithoutPassword()
    throws Exception
    {
        MockHttpSession session = loginAsAdmin();
        createUser("um_alice");
        createUser("um_bob");

        mockMvc.perform(get("/api/admin/users")
                        .session(session)
                        .param("page", "1")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                // 管理员自己 + alice + bob
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.records.length()").value(3))
                .andExpect(jsonPath("$.data.records[0].username").exists())
                .andExpect(jsonPath("$.data.records[0].role").exists())
                .andExpect(jsonPath("$.data.records[0].status").exists())
                .andExpect(jsonPath("$.data.records[0].createTime").exists())
                // 密码是 BCrypt 哈希，绝不能出现在任何响应里
                .andExpect(jsonPath("$.data.records[0].password").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/admin/users：关键字（用户名/昵称）、状态、角色筛选生效")
    void listUsersSupportsFilters()
    throws Exception
    {
        MockHttpSession session = loginAsAdmin();

        createUser("um_keyword_user");
        User bob = createUser("um_bob");
        bob.setNickname("小红");
        userMapper.updateById(bob);

        // 关键字匹配昵称
        mockMvc.perform(get("/api/admin/users")
                        .session(session)
                        .param("keyword", "小红"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].username").value("um_bob"));

        // 状态筛选
        bob.setStatus(0);
        userMapper.updateById(bob);
        mockMvc.perform(get("/api/admin/users")
                        .session(session)
                        .param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].username").value("um_bob"));

        // 角色筛选：只有一个管理员
        mockMvc.perform(get("/api/admin/users")
                        .session(session)
                        .param("role", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].role").value(1));
    }

    @Test
    @DisplayName("GET /api/admin/users：分页参数生效")
    void listUsersPaginates()
    throws Exception
    {
        MockHttpSession session = loginAsAdmin();
        createUser("um_p1");
        createUser("um_p2");
        createUser("um_p3");
        createUser("um_p4");
        createUser("um_p5");

        mockMvc.perform(get("/api/admin/users")
                        .session(session)
                        .param("page", "2")
                        .param("size", "2"))
                .andExpect(status().isOk())
                // 5 个普通用户 + 1 个管理员
                .andExpect(jsonPath("$.data.total").value(6))
                .andExpect(jsonPath("$.data.pages").value(3))
                .andExpect(jsonPath("$.data.current").value(2))
                .andExpect(jsonPath("$.data.records.length()").value(2));
    }

    /* ============ 启用 / 禁用 ============ */

    @Test
    @DisplayName("PUT /api/admin/users/{id}/status：禁用后无法登录，重新启用后恢复")
    void disableBlocksLoginUntilReenabled()
    throws Exception
    {
        MockHttpSession adminSession = loginAsAdmin();
        User target = createUser("um_victim", "password123", 0);

        // 禁用
        mockMvc.perform(put("/api/admin/users/" + target.getId() + "/status")
                        .session(adminSession)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("已禁用"));
        assertEquals(0, userMapper.selectById(target.getId()).getStatus());

        // 被禁用用户登录失败（HTTP 200 + body code=401，这是项目的错误格式约定）
        loginAttempt("um_victim", "password123")
                .andExpect(jsonPath("$.code").value(401));

        // 重新启用
        mockMvc.perform(put("/api/admin/users/" + target.getId() + "/status")
                        .session(adminSession)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        assertEquals(1, userMapper.selectById(target.getId()).getStatus());

        loginAttempt("um_victim", "password123")
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/status：不能禁用自己")
    void cannotDisableSelf()
    throws Exception
    {
        User admin = createUser("um_self", ADMIN_PASSWORD, 1);
        MockHttpSession session = loginAs("um_self", ADMIN_PASSWORD);

        mockMvc.perform(put("/api/admin/users/" + admin.getId() + "/status")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", containsString("不能禁用")));

        assertEquals(1, userMapper.selectById(admin.getId()).getStatus());
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/status：状态值只能是 0 或 1")
    void rejectsInvalidStatus()
    throws Exception
    {
        MockHttpSession session = loginAsAdmin();
        User target = createUser("um_status_invalid");

        mockMvc.perform(put("/api/admin/users/" + target.getId() + "/status")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("status", 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/status：用户不存在返回 code=400")
    void rejectsMissingUser()
    throws Exception
    {
        MockHttpSession session = loginAsAdmin();

        mockMvc.perform(put("/api/admin/users/999999/status")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    /* ============ 重置密码 ============ */

    @Test
    @DisplayName("PUT /api/admin/users/{id}/password：重置后旧密码失效，新密码可登录")
    void resetPasswordAllowsLoginWithNewPassword()
    throws Exception
    {
        MockHttpSession adminSession = loginAsAdmin();
        User target = createUser("um_reset", "password123", 0);

        mockMvc.perform(put("/api/admin/users/" + target.getId() + "/password")
                        .session(adminSession)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("newPassword", "newpass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("密码已重置"));

        // 库里是 BCrypt 哈希，不是明文
        User stored = userMapper.selectById(target.getId());
        assertTrue(stored.getPassword().startsWith("$2"), "应为 BCrypt 哈希");
        assertTrue(passwordEncoder.matches("newpass123", stored.getPassword()));

        // 旧密码失败，新密码成功
        loginAttempt("um_reset", "password123")
                .andExpect(jsonPath("$.code").value(401));
        loginAttempt("um_reset", "newpass123")
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/password：弱密码返回 code=400")
    void resetPasswordRejectsWeakPassword()
    throws Exception
    {
        MockHttpSession adminSession = loginAsAdmin();
        User target = createUser("um_weak");

        mockMvc.perform(put("/api/admin/users/" + target.getId() + "/password")
                        .session(adminSession)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("newPassword", "12345678"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id}/password：不能重置自己的密码")
    void cannotResetOwnPassword()
    throws Exception
    {
        User admin = createUser("um_reset_self", ADMIN_PASSWORD, 1);
        MockHttpSession session = loginAs("um_reset_self", ADMIN_PASSWORD);

        mockMvc.perform(put("/api/admin/users/" + admin.getId() + "/password")
                        .session(session)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("newPassword", "newpass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message", containsString("修改密码")));

        // 原密码仍然有效
        loginAttempt("um_reset_self", ADMIN_PASSWORD)
                .andExpect(jsonPath("$.code").value(200));
    }

    /* ============ 已禁用管理员的旧会话 ============ */

    @Test
    @DisplayName("已禁用的管理员，其旧 Session 不能再执行管理操作")
    void disabledAdminSessionCannotMutate()
    throws Exception
    {
        User adminA = createUser("um_admin_a", "password123", 1);
        createUser("um_admin_b", "password123", 1);
        User target = createUser("um_target");

        // A 先登录，拿到一个"禁用前"的会话
        MockHttpSession sessionA = loginAs("um_admin_a", "password123");
        MockHttpSession sessionB = loginAs("um_admin_b", "password123");

        // B 禁用 A
        mockMvc.perform(put("/api/admin/users/" + adminA.getId() + "/status")
                        .session(sessionB)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // A 的旧 Session 仍能通过角色检查，但业务层会拒绝
        mockMvc.perform(put("/api/admin/users/" + target.getId() + "/status")
                        .session(sessionA)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("status", 0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));
    }

    /* ============ 辅助 ============ */

    /**
     * 发起一次登录请求并返回结果断言器
     * 不用 loginAs：那个辅助方法断言 HTTP 200 并返回 Session，
     * 而这里要测的是"登录失败"这种 code=401 的业务响应
     */
    private org.springframework.test.web.servlet.ResultActions loginAttempt(String username, String password)
    throws Exception
    {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk());
    }
}
