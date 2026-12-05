package com.xiaoyao.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;

// @Slf4j：Lombok 注解，自动生成名为 log 的日志对象，可直接调用 log.info()/log.error() 等
@Slf4j
// @Configuration：Spring 注解，标识这是一个配置类，Spring 启动时会扫描并加载里面定义的 Bean
@Configuration
public class MyBatisPlusConfig
{

    /**
     * MyBatis-Plus 核心拦截器，注册分页插件等内部拦截器
     */
    // @Bean：Spring 注解，标识方法返回的对象交由 Spring 容器管理，其他地方可以注入使用
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor(
            // @Value：分页方言可配置。生产用 MySQL；测试跑在 H2 上，需要换成 H2 能解析的
            // LIMIT 语法，否则 selectPage 会直接报 SQL 语法错误
            @Value("${mybatis-plus.db-type:MYSQL}") String dbType)
    {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 分页拦截器：让 selectPage() 方法自动生成 LIMIT 语句，并查询总数
        interceptor.addInnerInterceptor(
                new PaginationInnerInterceptor(DbType.valueOf(dbType.trim().toUpperCase())));
        return interceptor;
    }

    /**
     * 自动填充处理器：插入和更新时自动设置 createTime / updateTime 字段
     * 配合实体类字段上的 @TableField(fill = FieldFill.INSERT) 使用
     */
    @Bean
    public MetaObjectHandler metaObjectHandler()
    {
        return new MetaObjectHandler()
        {
            // 执行 insert 时自动填充
            @Override
            public void insertFill(MetaObject metaObject)
            {
                LocalDateTime now = LocalDateTime.now();
                this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
                this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
            }

            // 执行 update 时自动填充
            @Override
            public void updateFill(MetaObject metaObject)
            {
                this.strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
            }
        };
    }
}
