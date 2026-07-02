package com.xiaoyao.config;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 测试专用配置类
 *
 * 与主配置 SecurityConfig 分离，方便在测试中：
 *   - 覆盖或替换某些 Bean（例如用 mock 版本代替真实实现）
 *   - 提供仅测试环境使用的工具（如测试用户构造器）
 *
 * 测试类通过 @Import(TestConfig.class) 或 @SpringBootTest 自动扫描来引入本配置
 */
// @TestConfiguration：Spring Boot 注解，标识这是一个"测试专用"配置类，仅在测试类主动引入时生效
@TestConfiguration
public class TestConfig
{

    /**
     * 测试环境用的密码编码器
     * 与生产 SecurityConfig 中的 passwordEncoder 分开，避免测试污染主配置
     */
    // @Bean：把方法返回的对象交由 Spring 容器管理，供测试类注入使用
    @Bean
    public PasswordEncoder testPasswordEncoder()
    {
        return new BCryptPasswordEncoder();
    }
}
