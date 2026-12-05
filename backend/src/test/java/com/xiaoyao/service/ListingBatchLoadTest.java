package com.xiaoyao.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.User;
import com.xiaoyao.mapper.CategoryMapper;
import com.xiaoyao.mapper.ListingFavoriteMapper;
import com.xiaoyao.mapper.UserMapper;
import com.xiaoyao.support.IntegrationTestBase;
import com.xiaoyao.vo.ListingSummaryVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;

import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 列表接口的批量加载测试（tasks.md T083：确认没有 N+1 查询）
 *
 * 为什么要单独一个测试类：
 *   @SpyBean 会改变应用上下文的 Bean 定义，Spring 的上下文缓存 key 随之变化，
 *   这个类会独占一个新上下文。放在这里就不会拖累其它测试类的启动速度。
 *
 * N+1 长什么样：
 *   朴素写法是"遍历当前页的每一条记录，各查一次分类、一次用户"，
 *   一页 20 条就是 1 + 20 + 20 = 41 条 SQL，条数一多接口就垮了。
 *   正确写法是"先把本页涉及的 id 收集起来，用 selectBatchIds 一次捞回来"，
 *   查询次数恒为 3（列表 + 分类 + 用户），与页大小无关。
 *
 * 这里用 Mockito spy 直接数 Mapper 的调用次数：
 *   - selectBatchIds 应当各被调用 1 次（不管一页有多少条）
 *   - selectById 应当一次都没被调用（它就是 N+1 的标志）
 */
class ListingBatchLoadTest extends IntegrationTestBase
{

    @Autowired
    private ListingService listingService;

    /**
     * 分类 Mapper 的 spy：用来数"到底查了几次分类"
     */
    @SpyBean
    private CategoryMapper spyCategoryMapper;

    /**
     * 用户 Mapper 的 spy：用来数"到底查了几次用户"
     */
    @SpyBean
    private UserMapper spyUserMapper;

    /**
     * 收藏 Mapper 的 spy：用来数"收藏相关的查询有没有退化成 N+1"
     *
     * 新增收藏功能后，这条断言必须同步扩展 ——
     * 否则"逐条查收藏数"这种 N+1 悄悄混进来，没人会发现。
     */
    @SpyBean
    private ListingFavoriteMapper spyListingFavoriteMapper;

    @Test
    @DisplayName("列表：不管一页多少条，分类和用户各只批量查 1 次")
    // any(Collection.class) 返回的是裸类型，编译器无法证明它满足
    // Collection<? extends Serializable>，这里显式压制告警
    @SuppressWarnings("unchecked")
    void pageListingsUsesBatchLoadInsteadOfNPlusOne()
    {
        // 造 12 条信息，分属 3 个分类、4 个用户
        Category catA = createCategory("批量分类A");
        Category catB = createCategory("批量分类B");
        Category catC = createCategory("批量分类C");

        User userA = createUser("batch_a");
        User userB = createUser("batch_b");
        User userC = createUser("batch_c");
        User userD = createUser("batch_d");

        Category[] categories = {catA, catB, catC};
        User[] users = {userA, userB, userC, userD};

        for (int i = 0; i < 12; i++)
        {
            createListing(1, categories[i % 3].getId(), "批量信息" + i, users[i % 4].getId(), 1);
        }

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 20);

        assertEquals(12, page.getRecords().size(), "12 条信息都应该查到");
        // 数据确实被补齐了（不只是查了没返回）
        assertTrue(page.getRecords().stream().allMatch(vo -> vo.getCategoryName() != null));
        assertTrue(page.getRecords().stream().allMatch(vo -> vo.getUserNickname() != null));

        // 关键断言：批量查询各一次，逐条查询零次
        verify(spyCategoryMapper, times(1)).selectBatchIds(any(Collection.class));
        verify(spyUserMapper, times(1)).selectBatchIds(any(Collection.class));
        verify(spyCategoryMapper, never()).selectById(anyLong());
        verify(spyUserMapper, never()).selectById(anyLong());
    }

    @Test
    @DisplayName("详情：单条信息的关联查询各一次（详情本来就只有一条，不存在 N+1）")
    void detailLoadsRelatedRowsOnce()
    {
        User user = createUser("detail_user");
        Category category = createCategory("详情分类");
        createListing(1, category.getId(), "详情信息", user.getId(), 1);

        listingService.getDetailById(
                listingService.pageListings(null, null, null, 1, 1).getRecords().get(0).getId());

        verify(spyCategoryMapper, atLeastOnce()).selectById(anyLong());
        verify(spyUserMapper, atLeastOnce()).selectById(anyLong());
    }

    @Test
    @DisplayName("列表：收藏数只批量聚合 1 次，不逐条查（N+1 的防线）")
    @SuppressWarnings("unchecked")
    void pageListingsCountsFavoritesInOneQuery()
    {
        User user = createUser("fav_batch_user");
        Category category = createCategory("收藏批量分类");
        for (int i = 0; i < 12; i++)
        {
            Listing listing = createListing(1, category.getId(), "收藏批量信息" + i, user.getId(), 1);
            // 造一些收藏记录：有收藏的、没收藏的混在一起
            if (i % 3 == 0)
            {
                createFavorite(user, listing);
            }
        }

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 20);

        assertEquals(12, page.getRecords().size(), "12 条信息都应该查到");
        // 数据确实被补齐了（不只是查了没返回）
        assertTrue(page.getRecords().stream().allMatch(vo -> vo.getFavoriteCount() != null));
        assertTrue(page.getRecords().stream().anyMatch(vo -> vo.getFavoriteCount() == 1),
                "有收藏记录的那条，收藏数应该是 1");

        // 关键断言：整页的收藏数只查一次
        verify(spyListingFavoriteMapper, times(1)).countByListingIds(any(Collection.class));
    }

    @Test
    @DisplayName("列表：未登录时压根不查'我收藏了哪些'（连 SQL 都不该发）")
    @SuppressWarnings("unchecked")
    void pageListingsSkipsFavoritedLookupForAnonymous()
    {
        User user = createUser("fav_anon_user");
        Category category = createCategory("匿名分类");
        createListing(1, category.getId(), "匿名信息", user.getId(), 1);

        listingService.pageListings(null, null, null, 1, 20);

        // 游客没有"我收藏了哪些"这回事，多发一条查询纯属浪费
        verify(spyListingFavoriteMapper, never()).selectFavoritedListingIds(anyLong(), any(Collection.class));
    }

    @Test
    @DisplayName("列表：已登录时'我收藏了哪些'只查 1 次")
    @SuppressWarnings("unchecked")
    void pageListingsLooksUpFavoritedIdsOnce()
    {
        User owner = createUser("fav_owner");
        User visitor = createUser("fav_visitor");
        Category category = createCategory("收藏状态分类");
        for (int i = 0; i < 12; i++)
        {
            Listing listing = createListing(1, category.getId(), "收藏状态信息" + i, owner.getId(), 1);
            if (i % 2 == 0)
            {
                createFavorite(visitor, listing);
            }
        }

        Page<ListingSummaryVO> page =
                listingService.pageListings(null, null, null, visitor.getId(), null, 1, 20);

        assertEquals(12, page.getRecords().size());
        // 已收藏的那 6 条 favorited = true，剩下的 false
        assertEquals(6, page.getRecords().stream().filter(vo -> Boolean.TRUE.equals(vo.getFavorited())).count());
        assertEquals(6, page.getRecords().stream().filter(vo -> Boolean.FALSE.equals(vo.getFavorited())).count());

        verify(spyListingFavoriteMapper, times(1)).selectFavoritedListingIds(anyLong(), any(Collection.class));
    }
}
