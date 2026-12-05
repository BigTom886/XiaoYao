package com.xiaoyao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// @Data：Lombok 注解，自动生成 getter/setter/toString/equals/hashCode 方法
@Data
// @TableName：MyBatis-Plus 注解，指定该实体类对应的数据库表名
@TableName("listing")

public class Listing
{

    // @TableId：MyBatis-Plus 注解，标识主键字段；IdType.AUTO 表示由数据库自增生成
    @TableId(type = IdType.AUTO)
    private Long id;

    // 类型：1-售卖, 2-求购
    private Integer type;

    // @TableField：MyBatis-Plus 注解，指定字段对应的数据库列名（用于驼峰与下划线不一致的情况）
    @TableField("category_id")
    private Long categoryId;

    private String title;

    private String description;

    // BigDecimal：Java 用于精确表示金额的类型，避免 double/float 的浮点误差
    private BigDecimal price;

    // 图片路径，JSON 数组字符串存储，如 ["a.jpg","b.jpg"]
    private String images;

    private String contact;

    @TableField("user_id")
    private Long userId;

    // 以下三个字段仅游戏账号类信息使用，其它分类可为 null
    @TableField("server_name")
    private String serverName; // 服务器名

    @TableField("account_level")
    private Integer accountLevel;

    @TableField("character_name")
    private String characterName;

    // 状态：0-已删除, 1-正常, 2-已隐藏, 3-已售出
    private Integer status;

    /**
     * 售出时间；null 表示仍在售
     *
     * 状态变为 3（已售出）时由 ListingService.markSold 写入，
     * 重新上架（状态回到 1）时清空。
     */
    @TableField("sold_time")
    private LocalDateTime soldTime;

    /**
     * 浏览量：每次打开详情页 +1
     *
     * 计数由 ListingService.recordView 通过一条 UPDATE 原子自增完成，
     * 绝不能在这里"读出来 +1 再写回去"（并发下会丢计数）。
     */
    @TableField("view_count")
    private Integer viewCount;

    @TableField("create_time")
    private LocalDateTime createTime;

    @TableField("update_time")
    private LocalDateTime updateTime;
}
