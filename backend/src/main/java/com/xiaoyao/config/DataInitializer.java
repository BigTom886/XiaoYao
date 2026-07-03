package com.xiaoyao.config;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xiaoyao.entity.User;
import com.xiaoyao.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
// CommandLineRunner：Spring Boot 提供的接口，任何实现该接口的 Bean 会在应用启动完成后
// 自动执行其 run() 方法。适合用来做启动时的初始化工作（数据修复、缓存预热等）。
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 启动时数据修复器
 *
 * 用途：修复 data.sql 里 admin 账号的密码 hash（历史遗留问题：种子 SQL 里存的
 *      是"password"的 BCrypt hash，而不是"admin123"）。
 *
 * 幂等性：每次启动都检查一次，只有当前 hash 不能匹配 admin123 时才重写；
 *        一旦修复完成，后续启动就变成 no-op（只做一次 matches 校验）。
 *
 * 为什么用启动修复而不是改 data.sql？
 *   1. BCrypt hash 每次生成都不同（盐随机），写死在 SQL 里不方便未来改密码
 *   2. 修复代码可以按需扩展（例如未来加更多默认账号或权限）
 *   3. 对已经在跑的数据库也生效 —— 不需要重建库
 */
// @Slf4j：Lombok 注解，自动生成 log 变量（等价于 private static final Logger log = LoggerFactory.getLogger(本类.class)）
@Slf4j
// @Component：Spring 注解，把该类注册为 Spring 容器的 Bean，配合 CommandLineRunner 才会被启动时调用
@Component
// @RequiredArgsConstructor：Lombok 注解，为所有 final 字段生成构造函数（Spring 会用它做构造器注入）
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner
{
    private static final String ADMIN_USERNAME = "admin";
    private static final String ADMIN_DEFAULT_PASSWORD = "admin123";

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args)
    {
        // 找到 admin 账号；找不到直接返回（data.sql 一定会插入，找不到通常是异常状态）
        QueryWrapper<User> wrapper = new QueryWrapper<>();
        wrapper.eq("username", ADMIN_USERNAME);
        User admin = userMapper.selectOne(wrapper);

        if (admin == null)
        {
            log.warn("未找到 admin 用户，跳过默认密码修复");
            return;
        }

        // matches：BCrypt 会用 hash 里嵌入的盐去哈希传入的明文，再与 hash 比对
        //          相等则说明明文正确 —— 无需知道盐是什么
        if (passwordEncoder.matches(ADMIN_DEFAULT_PASSWORD, admin.getPassword()))
        {
            // 已经是 admin123 的 hash，什么都不用做
            return;
        }

        // 当前 hash 对不上 admin123，重新加密并更新
        String newHash = passwordEncoder.encode(ADMIN_DEFAULT_PASSWORD);
        admin.setPassword(newHash);
        userMapper.updateById(admin);

        log.warn("已将 admin 账号密码重置为默认值：{}（登录后请及时修改）", ADMIN_DEFAULT_PASSWORD);
    }
}
