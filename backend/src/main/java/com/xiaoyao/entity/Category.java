package com.xiaoyao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

// @Data：Lombok 注解，自动生成 getter/setter/toString/equals/hashCode 方法
@Data
// @TableName：MyBatis-Plus 注解，指定该实体类对应的数据库表名
@TableName("category")
public class Category
{

    // @TableId：MyBatis-Plus 注解，标识主键字段；IdType.AUTO 表示由数据库自增生成
    @TableId(type = IdType.AUTO)
    private Long id;

    // 分类名称（唯一）
    private String name;

    // 图标 URL 或图标类名
    private String icon;

    // @TableField：MyBatis-Plus 注解，指定字段对应的数据库列名（用于驼峰与下划线不一致的情况）
    @TableField("sort_order")
    private Integer sortOrder;

    // 状态：0-禁用, 1-正常
    private Integer status;

    @TableField("create_time")
    private LocalDateTime createTime;

    @TableField("update_time")
    private LocalDateTime updateTime;
}
