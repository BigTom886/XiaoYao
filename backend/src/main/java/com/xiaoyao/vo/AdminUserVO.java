package com.xiaoyao.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理后台用户列表视图对象
 *
 * 为什么不直接返回 User 实体：
 *   User 带 password 字段，一旦被序列化就会把 BCrypt 哈希暴露给前端。
 *   这里用独立 VO 只挑选后台需要的字段，让"密码不出服务层"成为结构性保证，
 *   而不是依赖每处调用都记得 setPassword(null)。
 */
@Data
public class AdminUserVO
{

    private Long id;

    private String username;

    private String nickname;

    private String contact;

    /** 0-普通用户，1-管理员 */
    private Integer role;

    private String avatar;

    /** 0-禁用，1-正常（与 listing 的 0/1/2 语义不同，不要混用） */
    private Integer status;

    private LocalDateTime createTime;

    /** 从未登录过时为 null */
    private LocalDateTime lastLoginTime;
}
