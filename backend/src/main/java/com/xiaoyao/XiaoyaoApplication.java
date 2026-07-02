package com.xiaoyao;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 逍遥 - 游戏交易集市平台后端启动类
 *
 * 运行 main 方法即可启动内嵌的 Tomcat 服务器和整个 Spring 上下文
 */
// @SpringBootApplication：Spring Boot 核心注解，是三个注解的合体：
//   @SpringBootConfiguration - 标识配置类
//   @EnableAutoConfiguration - 启用自动装配（根据依赖自动配置数据源、Web 等）
//   @ComponentScan - 扫描当前包及子包下的所有 @Component/@Service/@Controller 等
@SpringBootApplication
// @MapperScan：MyBatis 注解，扫描指定包下所有 Mapper 接口并生成代理实现
// 加了这个后 Mapper 接口不必每个都写 @Mapper（本项目已经写了，加它是双保险）
@MapperScan("com.xiaoyao.mapper")
public class XiaoyaoApplication
{

    public static void main(String[] args)
    {
        SpringApplication.run(XiaoyaoApplication.class, args);
    }
}
