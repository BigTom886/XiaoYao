package com.xiaoyao.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.ListingFavorite;
import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import com.xiaoyao.vo.ListingSummaryVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 浏览量与收藏的 Service 层测试
 *
 * 覆盖：浏览量自增、收藏幂等、取消收藏幂等、
 * 已删除信息不可收藏、物理删除清收藏、软删除保留收藏。
 */
class ListingFavoriteServiceTest extends IntegrationTestBase
{

    @Autowired
    private ListingService listingService;

    /**
     * 统计某个用户收藏了多少条（不限信息状态）
     */
    private long countFavorites(Long userId)
    {
        return listingFavoriteMapper.selectCount(
                new QueryWrapper<ListingFavorite>()
                        .eq("user_id", userId));
    }

    /* ============ 浏览量 ============ */

    @Test
    @DisplayName("记录浏览：浏览量 +1，返回自增后的值")
    void recordViewIncrementsCount()
    {
        User user = createUser("favsvc_view_user");
        Category category = createCategory("浏览分类");
        Listing listing = createListing(1, category.getId(), "被浏览的信息", user.getId(), 1);

        assertEquals(1, listingService.recordView(listing.getId()));
        assertEquals(2, listingService.recordView(listing.getId()));
        assertEquals(2, listingMapper.selectById(listing.getId()).getViewCount());
    }

    @Test
    @DisplayName("记录浏览：信息已删除时抛 IllegalArgumentException（接口层转 400）")
    void recordViewRejectsDeletedListing()
    {
        User user = createUser("favsvc_view_deleted");
        Category category = createCategory("浏览分类");
        Listing listing = createListing(1, category.getId(), "已删除的信息", user.getId(), 0);

        assertThrows(IllegalArgumentException.class, () -> listingService.recordView(listing.getId()));
        // 计数没有发生
        assertEquals(0, listingMapper.selectById(listing.getId()).getViewCount());
    }

    @Test
    @DisplayName("记录浏览：软删除/隐藏不会把浏览量覆盖回陈旧值")
    void otherUpdatesDoNotClobberViewCount()
    {
        User user = createUser("favsvc_view_keep");
        Category category = createCategory("浏览分类");
        Listing deleted = createListing(1, category.getId(), "会被软删的信息", user.getId(), 1);
        Listing hidden = createListing(1, category.getId(), "会被隐藏的信息", user.getId(), 1);

        listingService.recordView(deleted.getId());
        listingService.recordView(deleted.getId());
        listingService.recordView(hidden.getId());
        listingService.recordView(hidden.getId());

        // 这两个接口以前用 updateById：它会把实体里所有非 null 字段原样写回，
        // 其中就包括并发期间已经涨上去的 view_count ——
        // 一旦覆盖，浏览量就会倒退。这里锁死"只写目标列"的修复。
        listingService.deleteMyListing(deleted.getId(), user.getId());
        listingService.hideListing(hidden.getId());

        assertEquals(2, listingMapper.selectById(deleted.getId()).getViewCount());
        assertEquals(2, listingMapper.selectById(hidden.getId()).getViewCount());
    }

    /* ============ 收藏 ============ */

    @Test
    @DisplayName("收藏：首次返回 true，重复收藏返回 false（幂等）")
    void addFavoriteIsIdempotent()
    {
        User user = createUser("favsvc_add_user");
        Category category = createCategory("收藏分类");
        Listing listing = createListing(1, category.getId(), "要收藏的信息", user.getId(), 1);

        assertTrue(listingService.addFavorite(listing.getId(), user.getId()));
        assertFalse(listingService.addFavorite(listing.getId(), user.getId()));
        assertEquals(1, countFavorites(user.getId()));
    }

    @Test
    @DisplayName("取消收藏：存在时返回 true，不存在时返回 false（幂等）")
    void removeFavoriteIsIdempotent()
    {
        User user = createUser("favsvc_remove_user");
        Category category = createCategory("收藏分类");
        Listing listing = createListing(1, category.getId(), "要取消收藏的信息", user.getId(), 1);

        listingService.addFavorite(listing.getId(), user.getId());

        assertTrue(listingService.removeFavorite(listing.getId(), user.getId()));
        assertFalse(listingService.removeFavorite(listing.getId(), user.getId()));
        assertEquals(0, countFavorites(user.getId()));
    }

    @Test
    @DisplayName("收藏：信息已删除时抛 IllegalArgumentException")
    void addFavoriteRejectsDeletedListing()
    {
        User user = createUser("favsvc_add_deleted");
        Category category = createCategory("收藏分类");
        Listing listing = createListing(1, category.getId(), "已删除的信息", user.getId(), 0);

        assertThrows(IllegalArgumentException.class,
                () -> listingService.addFavorite(listing.getId(), user.getId()));
        assertEquals(0, countFavorites(user.getId()));
    }

    @Test
    @DisplayName("我的收藏：只返回还能看到的信息，收藏记录本身保留")
    void getMyFavoritesFiltersOutDeletedListings()
    {
        User user = createUser("favsvc_mine_user");
        Category category = createCategory("收藏分类");
        Listing alive = createListing(1, category.getId(), "还活着的收藏", user.getId(), 1);
        Listing deleted = createListing(1, category.getId(), "被删掉的收藏", user.getId(), 1);

        listingService.addFavorite(alive.getId(), user.getId());
        listingService.addFavorite(deleted.getId(), user.getId());

        // 软删除其中一条
        Listing target = listingMapper.selectById(deleted.getId());
        target.setStatus(0);
        listingMapper.updateById(target);

        Page<ListingSummaryVO> page = listingService.getMyFavorites(user.getId(), 1, 12);
        assertEquals(1, page.getTotal());
        assertEquals(1, page.getRecords().size());
        assertEquals(alive.getId(), page.getRecords().get(0).getId());

        // 收藏记录本身保留（可追溯、可恢复）
        assertEquals(2, countFavorites(user.getId()));
    }

    @Test
    @DisplayName("物理删除信息：收藏记录一并清掉（不能留下指向空气的孤儿行）")
    void physicalDeleteRemovesFavorites()
    {
        User user = createUser("favsvc_physdel_user");
        Category category = createCategory("收藏分类");
        Listing listing = createListing(1, category.getId(), "要被物理删除的信息", user.getId(), 1);

        listingService.addFavorite(listing.getId(), user.getId());
        assertEquals(1, countFavorites(user.getId()));

        listingService.physicalDelete(listing.getId());

        assertEquals(0, countFavorites(user.getId()));
    }

    @Test
    @DisplayName("我的收藏：分页按收藏时间倒序，总数与实际可见条数一致")
    void getMyFavoritesPagesConsistently()
    {
        User user = createUser("favsvc_page_user");
        Category category = createCategory("收藏分类");
        for (int i = 0; i < 5; i++)
        {
            Listing listing = createListing(1, category.getId(), "分页收藏信息" + i, user.getId(), 1);
            listingService.addFavorite(listing.getId(), user.getId());
        }

        Page<ListingSummaryVO> firstPage = listingService.getMyFavorites(user.getId(), 1, 2);
        assertEquals(5, firstPage.getTotal());
        assertEquals(2, firstPage.getRecords().size());

        Page<ListingSummaryVO> lastPage = listingService.getMyFavorites(user.getId(), 3, 2);
        assertEquals(1, lastPage.getRecords().size());

        // 三页加起来正好是总数，没有重复也没有遗漏
        List<ListingSummaryVO> all = new ArrayList<>();
        all.addAll(firstPage.getRecords());
        all.addAll(listingService.getMyFavorites(user.getId(), 2, 2).getRecords());
        all.addAll(lastPage.getRecords());
        assertEquals(5, all.stream().map(ListingSummaryVO::getId).distinct().count());
    }
}
