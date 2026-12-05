package com.xiaoyao.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.dto.RegisterRequest;
import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import com.xiaoyao.vo.AdminUserVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UserService 单元测试
 *
 * 覆盖：注册（用户名唯一性、密码 BCrypt 加密、默认字段）、登录校验、
 * 以及按用户名查询这类基础能力。
 */
class UserServiceTest extends IntegrationTestBase
{

    @Autowired
    private UserService userService;

    /**
     * 构造一个合法的注册请求
     */
    private RegisterRequest registerRequest(String username, String password, String nickname)
    {
        RegisterRequest req = new RegisterRequest();
        req.setUsername(username);
        req.setPassword(password);
        req.setNickname(nickname);
        req.setContact("qq-10086");
        return req;
    }

    /* ============ 注册 ============ */

    @Test
    @DisplayName("注册成功：用户落库，密码被 BCrypt 加密，默认角色与状态正确")
    void registerCreatesUser()
    {
        User user = userService.register(registerRequest("newbie", "password123", "新玩家"));

        assertNotNull(user.getId(), "注册后应回填 id");
        assertEquals("newbie", user.getUsername());
        assertEquals("新玩家", user.getNickname());
        assertEquals(0, user.getRole(), "默认应为普通用户");
        assertEquals(1, user.getStatus(), "默认应为启用状态");

        // 落库校验
        User stored = userMapper.selectById(user.getId());
        assertNotNull(stored);
        assertEquals("newbie", stored.getUsername());
    }

    @Test
    @DisplayName("注册时密码以 BCrypt 哈希存储，绝不存明文")
    void registerHashesPassword()
    {
        String raw = "password123";
        User user = userService.register(registerRequest("hashuser", raw, null));

        User stored = userMapper.selectById(user.getId());
        assertNotNull(stored.getPassword());
        assertNotEquals(raw, stored.getPassword(), "数据库里不能是明文密码");
        // BCrypt 哈希以 $2a$ 开头
        assertTrue(stored.getPassword().startsWith("$2"), "应为 BCrypt 哈希，实际: " + stored.getPassword());
        // 且能校验通过
        assertTrue(passwordEncoder.matches(raw, stored.getPassword()));
    }

    @Test
    @DisplayName("注册：昵称为空时回退为用户名")
    void registerFallsBackToUsernameWhenNicknameBlank()
    {
        User user = userService.register(registerRequest("nonick", "password123", "   "));
        assertEquals("nonick", user.getNickname());
    }

    @Test
    @DisplayName("注册：用户名重复时抛出 IllegalArgumentException")
    void registerRejectsDuplicateUsername()
    {
        userService.register(registerRequest("dupuser", "password123", null));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> userService.register(registerRequest("dupuser", "password456", null)));
        assertTrue(e.getMessage().contains("已被占用"));
    }

    @Test
    @DisplayName("注册成功后返回对象里的密码字段被抹除")
    void registerStripsPasswordFromReturnedUser()
    {
        User user = userService.register(registerRequest("stripuser", "password123", null));
        assertNull(user.getPassword(), "返回给上层的用户对象不应带密码");
    }

    /* ============ 登录 ============ */

    @Test
    @DisplayName("登录成功：返回用户信息，密码被抹除")
    void loginSucceeds()
    {
        userService.register(registerRequest("loginuser", "password123", "登录用户"));

        User user = userService.login("loginuser", "password123");

        assertNotNull(user);
        assertEquals("loginuser", user.getUsername());
        assertNull(user.getPassword(), "登录返回的用户不应带密码");
    }

    @Test
    @DisplayName("登录成功：更新最后登录时间")
    void loginUpdatesLastLoginTime()
    {
        userService.register(registerRequest("timeuser", "password123", null));

        User user = userService.login("timeuser", "password123");

        assertNotNull(user);
        assertNotNull(user.getLastLoginTime(), "登录后应写入最后登录时间");
    }

    @Test
    @DisplayName("登录失败：密码错误返回 null")
    void loginFailsWithWrongPassword()
    {
        userService.register(registerRequest("wrongpw", "password123", null));
        assertNull(userService.login("wrongpw", "wrongpassword"));
    }

    @Test
    @DisplayName("登录失败：用户不存在返回 null")
    void loginFailsWhenUserMissing()
    {
        assertNull(userService.login("nobody", "password123"));
    }

    @Test
    @DisplayName("登录失败：账号被禁用返回 null")
    void loginFailsWhenAccountDisabled()
    {
        User user = userService.register(registerRequest("disabled", "password123", null));
        // 直接把状态改成禁用（0），模拟管理员封禁
        User stored = userMapper.selectById(user.getId());
        stored.setStatus(0);
        userMapper.updateById(stored);

        assertNull(userService.login("disabled", "password123"));
    }

    /* ============ 查询 ============ */

    @Test
    @DisplayName("existsByUsername：已存在返回 true，不存在返回 false")
    void existsByUsername()
    {
        userService.register(registerRequest("existsuser", "password123", null));

        assertTrue(userService.existsByUsername("existsuser"));
        assertFalse(userService.existsByUsername("ghostuser"));
    }

    @Test
    @DisplayName("findByUsername：能查到用户并含密码字段（供内部登录逻辑使用）")
    void findByUsernameReturnsUser()
    {
        userService.register(registerRequest("finduser", "password123", null));

        User user = userService.findByUsername("finduser");

        assertNotNull(user);
        assertEquals("finduser", user.getUsername());
        assertNotNull(user.getPassword(), "内部查询应保留密码字段");
    }

    @Test
    @DisplayName("findByUsername：查不到返回 null")
    void findByUsernameReturnsNullWhenMissing()
    {
        assertNull(userService.findByUsername("nobody"));
    }

    /* ============ 修改密码 ============ */

    @Test
    @DisplayName("修改密码：原密码正确时新密码生效，旧密码失效")
    void changePasswordSucceeds()
    {
        User user = userService.register(registerRequest("pwd_user", "password123", null));

        userService.changePassword(user.getId(), "password123", "newpass456");

        // 旧密码登不上了
        assertNull(userService.login("pwd_user", "password123"));
        // 新密码可以登
        assertNotNull(userService.login("pwd_user", "newpass456"));
    }

    @Test
    @DisplayName("修改密码：库里存的是新的 BCrypt 哈希，不是明文")
    void changePasswordStoresHash()
    {
        User user = userService.register(registerRequest("pwd_hash", "password123", null));
        String oldHash = userMapper.selectById(user.getId()).getPassword();

        userService.changePassword(user.getId(), "password123", "another789");

        String newHash = userMapper.selectById(user.getId()).getPassword();
        assertNotEquals(oldHash, newHash, "哈希应该变了");
        assertFalse(newHash.contains("another789"), "库里绝不能出现明文密码");
        assertTrue(newHash.startsWith("$2"), "应该是 BCrypt 哈希");
    }

    @Test
    @DisplayName("修改密码：原密码不对时拒绝（防别人趁你没锁屏改密码）")
    void changePasswordRejectsWrongOldPassword()
    {
        User user = userService.register(registerRequest("pwd_wrong", "password123", null));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> userService.changePassword(user.getId(), "wrongpass", "newpass456"));
        assertTrue(e.getMessage().contains("原密码"));

        // 密码没被改动
        assertNotNull(userService.login("pwd_wrong", "password123"));
    }

    @Test
    @DisplayName("修改密码：新旧密码相同时拒绝")
    void changePasswordRejectsSamePassword()
    {
        User user = userService.register(registerRequest("pwd_same", "password123", null));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> userService.changePassword(user.getId(), "password123", "password123"));
        assertTrue(e.getMessage().contains("相同"));
    }

    @Test
    @DisplayName("修改密码：用户不存在时拒绝")
    void changePasswordRejectsMissingUser()
    {
        assertThrows(IllegalArgumentException.class,
                () -> userService.changePassword(999_999L, "password123", "newpass456"));
    }

    /* ============ 管理后台 ============ */

    @Test
    @DisplayName("pageUsers：按关键字和状态筛选，返回 VO 不含密码")
    void pageUsersFiltersByKeywordAndStatus()
    {
        createUser("svc_admin", "password123", 1);
        createUser("svc_alice");
        User bob = createUser("svc_bob");
        bob.setStatus(0);
        userMapper.updateById(bob);

        // 关键字 "svc_" 能命中三个用户，叠加 status=0 后只剩 bob
        Page<AdminUserVO> page = userService.pageUsers("svc_", 0, null, 1, 20);

        assertEquals(1, page.getTotal());
        assertEquals("svc_bob", page.getRecords().get(0).getUsername());
        // AdminUserVO 根本没有 password 字段，编译期就保证了密码不会泄露
    }

    @Test
    @DisplayName("updateUserStatus：禁止禁用自己，重复调用保持幂等")
    void updateUserStatusGuardsAndIsIdempotent()
    {
        User admin = createUser("svc_guard_admin", "password123", 1);
        User target = createUser("svc_guard_target", "password123", 0);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> userService.updateUserStatus(admin.getId(), admin.getId(), 0));
        assertTrue(e.getMessage().contains("不能禁用"));
        assertEquals(1, userMapper.selectById(admin.getId()).getStatus());

        userService.updateUserStatus(admin.getId(), target.getId(), 0);
        // 第二次调用不应报错，也不应有副作用
        userService.updateUserStatus(admin.getId(), target.getId(), 0);
        assertEquals(0, userMapper.selectById(target.getId()).getStatus());
    }

    @Test
    @DisplayName("resetPassword：写入 BCrypt 哈希，旧密码失效、新密码生效")
    void resetPasswordStoresHash()
    {
        User admin = createUser("svc_reset_admin", "password123", 1);
        User target = createUser("svc_reset_target", "password123", 0);

        userService.resetPassword(admin.getId(), target.getId(), "newpass123");

        User stored = userMapper.selectById(target.getId());
        assertTrue(stored.getPassword().startsWith("$2"), "应为 BCrypt 哈希");
        assertTrue(passwordEncoder.matches("newpass123", stored.getPassword()));

        assertNull(userService.login("svc_reset_target", "password123"));
        assertNotNull(userService.login("svc_reset_target", "newpass123"));
    }

    @Test
    @DisplayName("resetPassword：不能重置自己的密码")
    void resetPasswordRejectsSelf()
    {
        User admin = createUser("svc_self_reset_admin", "password123", 1);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> userService.resetPassword(admin.getId(), admin.getId(), "newpass123"));
        assertTrue(e.getMessage().contains("修改密码"));
    }

    @Test
    @DisplayName("已禁用管理员的旧会话调用管理方法会被拒绝")
    void disabledAdminOperatorRejected()
    {
        User admin = createUser("svc_disabled_admin", "password123", 1);
        User target = createUser("svc_disabled_target");

        // 模拟"管理员被禁用，但旧 Session 还没过期"
        User stored = userMapper.selectById(admin.getId());
        stored.setStatus(0);
        userMapper.updateById(stored);

        assertThrows(SecurityException.class,
                () -> userService.updateUserStatus(admin.getId(), target.getId(), 0));
    }
}
