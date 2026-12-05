package com.xiaoyao.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ListingMapper 测试
 *
 * 覆盖 MyBatis-Plus BaseMapper 提供的基础 CRUD 与分页能力，
 * 以及 QueryWrapper 的条件拼装是否正确。
 */
class ListingMapperTest extends IntegrationTestBase
{

    @Test
    @DisplayName("insert 后主键被回填，且能原样查回来")
    void insertAndSelectById()
    {
        User user = createUser("mapper_user");
        Category category = createCategory("装备");

        Listing listing = new Listing();
        listing.setType(1);
        listing.setCategoryId(category.getId());
        listing.setTitle("测试用装备");
        listing.setDescription("描述");
        listing.setPrice(new BigDecimal("88.80"));
        listing.setContact("qq-1");
        listing.setUserId(user.getId());
        listing.setStatus(1);

        int affected = listingMapper.insert(listing);

        assertEquals(1, affected);
        assertNotNull(listing.getId(), "insert 后 id 应被自动回填");

        Listing loaded = listingMapper.selectById(listing.getId());
        assertNotNull(loaded);
        assertEquals("测试用装备", loaded.getTitle());
        assertEquals(new BigDecimal("88.80"), loaded.getPrice());
        assertEquals(1, loaded.getType());
        assertEquals(user.getId(), loaded.getUserId());
    }

    @Test
    @DisplayName("updateById 只改动指定字段")
    void updateById()
    {
        User user = createUser("mapper_update");
        Category category = createCategory("丹药");
        Listing listing = createListing(1, category.getId(), "原始标题", user.getId(), 1);

        listing.setTitle("新标题");
        listing.setStatus(2);
        int affected = listingMapper.updateById(listing);

        assertEquals(1, affected);

        Listing loaded = listingMapper.selectById(listing.getId());
        assertEquals("新标题", loaded.getTitle());
        assertEquals(2, loaded.getStatus());
        // 未改动的字段保持原值
        assertEquals("qq-123456", loaded.getContact());
    }

    @Test
    @DisplayName("deleteById 物理删除后查不到")
    void deleteById()
    {
        User user = createUser("mapper_delete");
        Category category = createCategory("其他");
        Listing listing = createListing(1, category.getId(), "待删除", user.getId(), 1);

        int affected = listingMapper.deleteById(listing.getId());

        assertEquals(1, affected);
        assertNull(listingMapper.selectById(listing.getId()));
    }

    @Test
    @DisplayName("selectById 查不存在的 id 返回 null")
    void selectByIdWhenMissing()
    {
        assertNull(listingMapper.selectById(999_999L));
    }

    @Test
    @DisplayName("selectPage 分页：总数正确，每页条数正确")
    void selectPagePaginates()
    {
        User user = createUser("mapper_page");
        Category category = createCategory("账号");

        // 造 5 条信息
        for (int i = 1; i <= 5; i++)
        {
            createListing(1, category.getId(), "第" + i + "条", user.getId(), 1);
        }

        Page<Listing> page = listingMapper.selectPage(new Page<>(1, 2), new QueryWrapper<>());

        assertEquals(5L, page.getTotal(), "总数应为 5");
        assertEquals(2, page.getRecords().size(), "第一页应返回 2 条");
        assertEquals(2L, page.getSize());
        assertEquals(1L, page.getCurrent());
        assertEquals(3L, page.getPages(), "5 条 / 每页 2 条 = 3 页");
    }

    @Test
    @DisplayName("selectPage 翻到第二页返回剩余数据")
    void selectPageSecondPage()
    {
        User user = createUser("mapper_page2");
        Category category = createCategory("账号");

        for (int i = 1; i <= 5; i++)
        {
            createListing(1, category.getId(), "第" + i + "条", user.getId(), 1);
        }

        Page<Listing> page = listingMapper.selectPage(new Page<>(2, 2), new QueryWrapper<>());

        assertEquals(5L, page.getTotal());
        assertEquals(2, page.getRecords().size());
        assertEquals(2L, page.getCurrent());
    }

    @Test
    @DisplayName("QueryWrapper 条件过滤：type + status 组合生效")
    void queryWrapperFilters()
    {
        User user = createUser("mapper_query");
        Category category = createCategory("装备");

        createListing(1, category.getId(), "卖一件装备", user.getId(), 1);
        createListing(2, category.getId(), "求购一件装备", user.getId(), 1);
        createListing(1, category.getId(), "已隐藏的装备", user.getId(), 2);
        createListing(1, category.getId(), "已删除的装备", user.getId(), 0);

        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        wrapper.eq("type", 1).eq("status", 1);
        List<Listing> list = listingMapper.selectList(wrapper);

        assertEquals(1, list.size());
        assertEquals("卖一件装备", list.get(0).getTitle());
    }

    @Test
    @DisplayName("selectCount 统计符合条件的条数")
    void selectCountWorks()
    {
        User user = createUser("mapper_count");
        Category category = createCategory("装备");

        createListing(1, category.getId(), "A", user.getId(), 1);
        createListing(1, category.getId(), "B", user.getId(), 1);
        createListing(2, category.getId(), "C", user.getId(), 1);

        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        wrapper.eq("type", 1);

        assertEquals(2L, listingMapper.selectCount(wrapper));
    }

    @Test
    @DisplayName("selectList 按 create_time 倒序")
    void orderByCreateTimeDesc()
    {
        User user = createUser("mapper_order");
        Category category = createCategory("装备");

        Listing older = createListing(1, category.getId(), "较早发布", user.getId(), 1);
        Listing newer = createListing(1, category.getId(), "较晚发布", user.getId(), 1);

        // 显式改一下时间，避免同毫秒插入导致顺序不稳定
        older.setCreateTime(java.time.LocalDateTime.of(2026, 1, 1, 10, 0));
        newer.setCreateTime(java.time.LocalDateTime.of(2026, 6, 1, 10, 0));
        listingMapper.updateById(older);
        listingMapper.updateById(newer);

        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        wrapper.orderByDesc("create_time");
        List<Listing> list = listingMapper.selectList(wrapper);

        assertTrue(list.size() >= 2);
        assertEquals("较晚发布", list.get(0).getTitle());
    }
}
