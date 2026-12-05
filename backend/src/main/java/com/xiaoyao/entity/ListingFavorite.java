package com.xiaoyao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 收藏关系实体（listing_favorite 表）
 *
 * 一行 = "某个用户收藏了某条信息"。
 *
 * 设计要点：
 *   - 表上有唯一键 (user_id, listing_id)，保证同一个人对同一条信息只能收藏一次。
 *     这是幂等性的最后一道防线：Service 层虽然已经先查再插，
 *     但并发下两个请求可能都查到"还没收藏"，靠唯一键把其中一个挡下来
 *   - createTime 不声明自动填充（fill = FieldFill.INSERT），
 *     跟 Listing 一样交给数据库的 DEFAULT CURRENT_TIMESTAMP ——
 *     MyBatis-Plus 的 NOT_NULL 插入策略会跳过 null 字段，
 *     所以这一列能正确地落到 DB 默认值上
 */
@Data
// @TableName：MyBatis-Plus 注解，指定该实体类对应的数据库表名
@TableName("listing_favorite")
public class ListingFavorite
{

    // @TableId：MyBatis-Plus 注解，标识主键字段；IdType.AUTO 表示由数据库自增生成
    @TableId(type = IdType.AUTO)
    private Long id;

    // @TableField：MyBatis-Plus 注解，指定字段对应的数据库列名（驼峰与下划线不一致时必须显式声明）
    @TableField("user_id")
    private Long userId;

    @TableField("listing_id")
    private Long listingId;

    @TableField("create_time")
    private LocalDateTime createTime;
}
