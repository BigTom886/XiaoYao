package com.xiaoyao.config;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xiaoyao.entity.User;
import com.xiaoyao.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
// CommandLineRunner：Spring Boot 提供的接口，任何实现该接口的 Bean 会在应用启动完成后
// 自动执行其 run() 方法。适合用来做启动时的初始化工作（数据修复、缓存预热等）。
import org.springframework.boot.CommandLineRunner;
// @Profile：让这个 Bean 只在非 test 环境生效 —— 测试库由测试自己造数据，
// 种子管理员会干扰"用户总数"之类的断言
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 启动时初始化默认管理员账号
 *
 * 行为（按优先级）：
 *   1. wangcheng 已存在 → 不动它的密码，只在仍使用默认密码时打一条告警
 *   2. wangcheng 不存在、旧的 admin 存在 → 把 admin 改名为 wangcheng，
 *      并设置初始密码（兼容已经建过库的环境，不用重跑 data.sql）
 *   3. 两个都不存在 → 新建 wangcheng
 *
 * 为什么不再"每次启动都把密码重置成默认值"：
 *   管理员登录后改了密码，下次重启又被改回去 —— 这既让人以为"改了没用"，
 *   也让默认密码永远在线。现在只在账号不存在时写入初始密码。
 */
// @Slf4j：Lombok 注解，自动生成 log 变量（等价于 private static final Logger log = LoggerFactory.getLogger(本类.class)）
@Slf4j
// @Component：Spring 注解，把该类注册为 Spring 容器的 Bean，配合 CommandLineRunner 才会被启动时调用
@Component
// 测试环境不执行：见类注释
@Profile("!test")
// @RequiredArgsConstructor：Lombok 注解，为所有 final 字段生成构造函数（Spring 会用它做构造器注入）
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner
{
    /** 默认管理员用户名 */
    private static final String ADMIN_USERNAME = "wangcheng";

    /** 默认管理员初始密码（首次创建时使用，登录后应立即修改） */
    private static final String ADMIN_DEFAULT_PASSWORD = "wangcheng666";

    /** 旧版本种子数据里的管理员用户名，兼容已存在的数据库 */
    private static final String LEGACY_ADMIN_USERNAME = "admin";

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args)
    {
        User admin = findByUsername(ADMIN_USERNAME);

        if (admin != null)
        {
            // 账号已存在：绝不覆盖用户自己改过的密码，只提示默认密码还没换
            if (passwordEncoder.matches(ADMIN_DEFAULT_PASSWORD, admin.getPassword()))
            {
                log.warn("管理员 {} 仍在使用默认密码，请登录后立即修改", ADMIN_USERNAME);
            }
            return;
        }

        // 老库：把历史 admin 账号平滑迁移成 wangcheng
        User legacy = findByUsername(LEGACY_ADMIN_USERNAME);
        if (legacy != null)
        {
            legacy.setUsername(ADMIN_USERNAME);
            legacy.setPassword(passwordEncoder.encode(ADMIN_DEFAULT_PASSWORD));
            legacy.setUpdateTime(LocalDateTime.now());
            userMapper.updateById(legacy);
            log.warn("已将历史管理员 {} 重命名为 {} 并设置初始密码，请登录后立即修改",
                    LEGACY_ADMIN_USERNAME, ADMIN_USERNAME);
            return;
        }

        // 全新库（没跑过 data.sql，或 data.sql 被改过）：直接创建
        User created = new User();
        created.setUsername(ADMIN_USERNAME);
        created.setPassword(passwordEncoder.encode(ADMIN_DEFAULT_PASSWORD));
        created.setNickname("管理员");
        created.setContact("admin@xiaoyao.com");
        created.setRole(1);
        created.setStatus(1);
        created.setCreateTime(LocalDateTime.now());
        created.setUpdateTime(LocalDateTime.now());
        userMapper.insert(created);
        log.warn("已创建管理员 {}，请登录后立即修改默认密码", ADMIN_USERNAME);
    }

    /**
     * 按用户名查用户；查不到返回 null
     */
    private User findByUsername(String username)
    {
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", username);
        return userMapper.selectOne(wrapper);
    }
}
