package com.xiaoyao.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.entity.User;
import com.xiaoyao.service.ListingService;
import com.xiaoyao.service.UserService;
import com.xiaoyao.vo.ListingSummaryVO;
import com.xiaoyao.vo.Result;
import com.xiaoyao.vo.UserProfileVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户公开主页
 *
 * 为什么需要它：
 *   卖家是否靠谱，是游戏交易里用户最关心、也最没依据的一件事。
 *   看完一条信息后能点进发布者主页、看到"他还在卖什么、什么时候注册的"，
 *   是把陌生交易变成可判断交易的最低成本手段。
 *
 * 隐私边界（重要）：
 *   这里只暴露昵称、头像、注册时间、公开信息数量。
 *   不返回 username（防撞库）、不返回 contact（联系方式只在详情页按条展示），
 *   也不返回 status / role 这类内部字段。
 */
@RestController
@Tag(name = "用户", description = "用户公开主页（仅昵称等公开信息）")
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController
{

    private final UserService userService;
    private final ListingService listingService;

    /** 主页首屏带多少条最近信息 —— 够填满一屏网格，剩下的走分页接口 */
    private static final int RECENT_LISTING_LIMIT = 8;

    /**
     * 获取用户公开主页
     * 访问: GET /api/users/{id}
     *
     * 返回昵称、注册时间、公开信息总数，外加最近几条信息 ——
     * 首屏一次请求就能渲染完整页面，不用先拿资料再拉列表。
     */
    @GetMapping("/{id}")
    public Result<UserProfileVO> profile(@PathVariable Long id, Authentication authentication)
    {
        User user = userService.findById(id);
        // 被禁用或已注销的账号对外表现为"不存在"
        if (user == null || user.getStatus() == null || user.getStatus() != 1)
        {
            return Result.error(404, "用户不存在");
        }

        // 游客访问时 currentUserId 为 null，卡片上的"已收藏"标记整体不出现
        Long currentUserId = userService.resolveCurrentUserId(authentication);

        UserProfileVO vo = new UserProfileVO();
        vo.setId(user.getId());
        vo.setNickname(userService.displayName(user));
        vo.setAvatar(user.getAvatar());
        vo.setCreateTime(user.getCreateTime());
        vo.setListingCount(listingService.countUserPublicListings(id));
        vo.setRecentListings(
                listingService.getUserPublicListings(id, currentUserId, 1, RECENT_LISTING_LIMIT).getRecords());
        return Result.success(vo);
    }

    /**
     * 分页查询某个用户公开发布的信息
     * 访问: GET /api/users/{id}/listings?page=1&size=12
     *
     * 单独一个接口是因为主页需要"加载更多"：
     * 主页接口只带最近 8 条，翻页走这里，避免每次都把用户资料重复传一遍。
     */
    @GetMapping("/{id}/listings")
    public Result<Page<ListingSummaryVO>> listings(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "12") int size,
            Authentication authentication)
    {
        User user = userService.findById(id);
        if (user == null || user.getStatus() == null || user.getStatus() != 1)
        {
            return Result.error(404, "用户不存在");
        }
        Long currentUserId = userService.resolveCurrentUserId(authentication);
        return Result.success(listingService.getUserPublicListings(id, currentUserId, page, size));
    }
}
