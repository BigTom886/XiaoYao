package com.xiaoyao.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户公开主页的视图对象
 *
 * 只包含"别人可以看"的字段。特意不含：
 *   - username：登录名属于账号隐私，公开出去会方便撞库和社工
 *   - contact：联系方式只在信息详情页里按条展示（还要用户主动点开），
 *     不该在主页一次性暴露
 *   - status / role：内部管理字段
 *
 * 目前 avatar 列存在但还没有上传头像的功能，先原样透传，
 * 前端在没有头像时用昵称首字做占位。
 */
@Data
public class UserProfileVO
{

    /** 用户 ID */
    private Long id;

    /** 昵称（为空时由服务端回退成用户名） */
    private String nickname;

    /** 头像 URL，没设置时为 null */
    private String avatar;

    /** 注册时间 —— 主页上展示成"加入于 X"，是判断卖家新老的一个粗信号 */
    private LocalDateTime createTime;

    /** 该用户当前公开可见（status=1）的信息数量 */
    private Long listingCount;

    /** 最近发布的若干条信息，主页首屏直接用，省一次请求 */
    private List<ListingSummaryVO> recentListings;
}
