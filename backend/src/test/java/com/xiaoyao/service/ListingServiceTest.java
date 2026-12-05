package com.xiaoyao.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.dto.ListingRequest;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.User;
import com.xiaoyao.support.IntegrationTestBase;
import com.xiaoyao.vo.ListingDetailVO;
import com.xiaoyao.vo.ListingSummaryVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ListingService 单元测试
 *
 * 覆盖：公开浏览（分页 / 类型筛选 / 分类筛选 / 关键词搜索 / 空结果）、
 * 详情查询、发布、绑定图片、管理与删除，以及越权防护。
 */
class ListingServiceTest extends IntegrationTestBase
{

    @Autowired
    private ListingService listingService;

    /**
     * 构造一个合法的发布请求
     */
    private ListingRequest listingRequest(Integer type, Long categoryId, String title, String description)
    {
        ListingRequest req = new ListingRequest();
        req.setType(type);
        req.setCategoryId(categoryId);
        req.setTitle(title);
        req.setDescription(description);
        req.setPrice(new BigDecimal("50.00"));
        req.setContact("qq-999");
        return req;
    }

    /**
     * 造一张合法的 PNG 图片
     */
    private MultipartFile fakeImage(String name)
    {
        return new MockMultipartFile(
                "files",
                name,
                "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
    }

    /* ============ 公开浏览：分页与筛选 ============ */

    @Test
    @DisplayName("分页查询：只返回状态正常的信息")
    void pageListingsOnlyReturnsNormalStatus()
    {
        User user = createUser("page_user");
        Category category = createCategory("装备");

        createListing(1, category.getId(), "正常的信息", user.getId(), 1);
        createListing(1, category.getId(), "已隐藏的信息", user.getId(), 2);
        createListing(1, category.getId(), "已删除的信息", user.getId(), 0);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 10);

        assertEquals(1L, page.getTotal());
        assertEquals("正常的信息", page.getRecords().get(0).getTitle());
    }

    @Test
    @DisplayName("分页查询：按类型筛选")
    void pageListingsFiltersByType()
    {
        User user = createUser("type_user");
        Category category = createCategory("装备");

        createListing(1, category.getId(), "售卖信息", user.getId(), 1);
        createListing(2, category.getId(), "求购信息", user.getId(), 1);

        Page<ListingSummaryVO> sale = listingService.pageListings(1, null, null, 1, 10);
        assertEquals(1L, sale.getTotal());
        assertEquals("售卖信息", sale.getRecords().get(0).getTitle());

        Page<ListingSummaryVO> wanted = listingService.pageListings(2, null, null, 1, 10);
        assertEquals(1L, wanted.getTotal());
        assertEquals("求购信息", wanted.getRecords().get(0).getTitle());
    }

    @Test
    @DisplayName("分页查询：按分类筛选")
    void pageListingsFiltersByCategory()
    {
        User user = createUser("cat_user");
        Category catA = createCategory("宠物装备");
        Category catB = createCategory("丹药");

        createListing(1, catA.getId(), "装备类", user.getId(), 1);
        createListing(1, catB.getId(), "丹药类", user.getId(), 1);

        Page<ListingSummaryVO> page = listingService.pageListings(null, catA.getId(), null, 1, 10);

        assertEquals(1L, page.getTotal());
        assertEquals("装备类", page.getRecords().get(0).getTitle());
    }

    @Test
    @DisplayName("分页查询：关键词同时匹配标题和描述")
    void pageListingsSearchesTitleAndDescription()
    {
        User user = createUser("kw_user");
        Category category = createCategory("装备");

        Listing byTitle = createListing(1, category.getId(), "出售极品宝石", user.getId(), 1);
        byTitle.setDescription("普通描述");
        listingMapper.updateById(byTitle);

        Listing byDesc = createListing(1, category.getId(), "普通标题", user.getId(), 1);
        byDesc.setDescription("描述里提到了宝石这个词");
        listingMapper.updateById(byDesc);

        createListing(1, category.getId(), "毫不相关", user.getId(), 1);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, "宝石", 1, 10);

        assertEquals(2L, page.getTotal(), "标题命中和描述命中都应算进去");
    }

    @Test
    @DisplayName("分页查询：关键词为空白时不做筛选")
    void pageListingsIgnoresBlankKeyword()
    {
        User user = createUser("blank_kw");
        Category category = createCategory("装备");

        createListing(1, category.getId(), "A", user.getId(), 1);
        createListing(1, category.getId(), "B", user.getId(), 1);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, "   ", 1, 10);
        assertEquals(2L, page.getTotal());
    }

    @Test
    @DisplayName("分页查询：没有匹配结果时返回空页而不是 null")
    void pageListingsReturnsEmptyPage()
    {
        User user = createUser("empty_user");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "宝石", user.getId(), 1);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, "不存在的关键词", 1, 10);

        assertNotNull(page);
        assertEquals(0L, page.getTotal());
        assertTrue(page.getRecords().isEmpty());
    }

    @Test
    @DisplayName("分页查询：按发布时间倒序")
    void pageListingsOrdersByCreateTimeDesc()
    {
        User user = createUser("order_user");
        Category category = createCategory("装备");

        Listing older = createListing(1, category.getId(), "较早发布", user.getId(), 1);
        Listing newer = createListing(1, category.getId(), "较晚发布", user.getId(), 1);
        older.setCreateTime(java.time.LocalDateTime.of(2026, 1, 1, 10, 0));
        newer.setCreateTime(java.time.LocalDateTime.of(2026, 6, 1, 10, 0));
        listingMapper.updateById(older);
        listingMapper.updateById(newer);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 10);

        assertEquals("较晚发布", page.getRecords().get(0).getTitle());
    }

    /* ============ 详情 ============ */

    @Test
    @DisplayName("getById：状态非正常时返回 null")
    void getByIdReturnsNullForNonNormalStatus()
    {
        User user = createUser("detail_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "隐藏的信息", user.getId(), 2);

        assertNull(listingService.getById(listing.getId()));
    }

    @Test
    @DisplayName("getDetailById：补齐分类名、发布者昵称，并把图片解析成数组")
    void getDetailByIdEnrichesListing()
    {
        User user = createUser("enrich_user");
        user.setNickname("逍遥玩家");
        userMapper.updateById(user);

        Category category = createCategory("宠物装备");
        Listing listing = createListing(1, category.getId(), "出售极品凤凰", user.getId(), 1);
        listing.setImages("/uploads/listings/a.jpg,/uploads/listings/b.jpg");
        listing.setPrice(new BigDecimal("500.00"));
        listing.setDescription("满级凤凰，技能全满");
        listingMapper.updateById(listing);

        ListingDetailVO vo = listingService.getDetailById(listing.getId());

        assertNotNull(vo);
        assertEquals("出售极品凤凰", vo.getTitle());
        assertEquals("满级凤凰，技能全满", vo.getDescription());
        assertEquals("宠物装备", vo.getCategoryName());
        assertEquals("逍遥玩家", vo.getUserNickname());
        assertEquals(new BigDecimal("500.00"), vo.getPrice());
        assertEquals(2, vo.getImages().size());
        assertEquals("/uploads/listings/a.jpg", vo.getImages().get(0));
        assertEquals("/uploads/listings/b.jpg", vo.getImages().get(1));
    }

    @Test
    @DisplayName("getDetailById：没有图片时返回空列表而不是 null")
    void getDetailByIdReturnsEmptyImageList()
    {
        User user = createUser("noimg_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "无图信息", user.getId(), 1);

        ListingDetailVO vo = listingService.getDetailById(listing.getId());

        assertNotNull(vo);
        assertNotNull(vo.getImages());
        assertTrue(vo.getImages().isEmpty());
    }

    @Test
    @DisplayName("getDetailById：昵称为空时回退为用户名")
    void getDetailByIdFallsBackToUsername()
    {
        User user = createUser("fallback_user");
        // 注意：MyBatis-Plus 的 updateById 默认跳过 null 字段，所以这里用空串而不是 null 来模拟"昵称为空"
        user.setNickname("");
        userMapper.updateById(user);

        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "信息", user.getId(), 1);

        ListingDetailVO vo = listingService.getDetailById(listing.getId());

        assertNotNull(vo);
        assertEquals("fallback_user", vo.getUserNickname());
    }

    @Test
    @DisplayName("getDetailById：信息不存在时返回 null")
    void getDetailByIdReturnsNullWhenMissing()
    {
        assertNull(listingService.getDetailById(999_999L));
    }

    /* ============ 发布 ============ */

    @Test
    @DisplayName("发布成功：userId 取自参数，标题与描述被 trim")
    void createListingTrimsAndAssignsUserId()
    {
        User user = createUser("publish_user");
        Category category = createCategory("装备");

        Listing created = listingService.createListing(
                listingRequest(1, category.getId(), "  出售装备  ", "  描述内容  "), user.getId());

        assertNotNull(created.getId());
        assertEquals(user.getId(), created.getUserId(), "userId 必须来自服务端参数，不能由客户端指定");
        assertEquals("出售装备", created.getTitle());
        assertEquals("描述内容", created.getDescription());
        assertEquals(1, created.getStatus(), "新发布的信息状态应为正常");

        Listing stored = listingMapper.selectById(created.getId());
        assertEquals("出售装备", stored.getTitle());
    }

    @Test
    @DisplayName("发布失败：分类不存在时抛出 IllegalArgumentException")
    void createListingRejectsUnknownCategory()
    {
        User user = createUser("bad_cat_user");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> listingService.createListing(
                        listingRequest(1, 999_999L, "标题", "描述"), user.getId()));
        assertTrue(e.getMessage().contains("分类不存在"));
    }

    @Test
    @DisplayName("发布失败：分类被停用时抛出 IllegalArgumentException")
    void createListingRejectsDisabledCategory()
    {
        User user = createUser("disabled_cat_user");
        Category category = createCategory("停用分类");
        category.setStatus(0);
        categoryMapper.updateById(category);

        assertThrows(IllegalArgumentException.class,
                () -> listingService.createListing(
                        listingRequest(1, category.getId(), "标题", "描述"), user.getId()));
    }

    @Test
    @DisplayName("发布：价格允许为空（面议）")
    void createListingAllowsNullPrice()
    {
        User user = createUser("nullprice_user");
        Category category = createCategory("装备");

        ListingRequest req = listingRequest(1, category.getId(), "面议信息", "描述");
        req.setPrice(null);

        Listing created = listingService.createListing(req, user.getId());
        assertNull(created.getPrice());
    }

    /* ============ 绑定图片 ============ */

    @Test
    @DisplayName("绑定图片：作者本人上传成功，返回全部图片 URL")
    void attachImagesWorksForAuthor()
    {
        User user = createUser("img_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "带图信息", user.getId(), 1);

        List<String> urls = listingService.attachImages(listing.getId(), user.getId(),
                new MultipartFile[]{fakeImage("a.png"), fakeImage("b.png")});

        assertEquals(2, urls.size());
        assertTrue(urls.get(0).startsWith("/uploads/listings/"));

        Listing stored = listingMapper.selectById(listing.getId());
        assertEquals(2, stored.getImages().split(",").length);
    }

    @Test
    @DisplayName("绑定图片：超过 5 张上限时拒绝")
    void attachImagesRejectsOverLimit()
    {
        User user = createUser("limit_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "多图信息", user.getId(), 1);

        MultipartFile[] files = new MultipartFile[6];
        for (int i = 0; i < 6; i++)
        {
            files[i] = fakeImage("f" + i + ".png");
        }

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> listingService.attachImages(listing.getId(), user.getId(), files));
        assertTrue(e.getMessage().contains("不能超过"));
    }

    @Test
    @DisplayName("绑定图片：非作者上传被拒绝（越权防护）")
    void attachImagesRejectsNonAuthor()
    {
        User owner = createUser("owner_user");
        User other = createUser("other_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "别人的信息", owner.getId(), 1);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> listingService.attachImages(listing.getId(), other.getId(),
                        new MultipartFile[]{fakeImage("x.png")}));
        assertTrue(e.getMessage().contains("无权"));
    }

    @Test
    @DisplayName("绑定图片：信息不存在时拒绝")
    void attachImagesRejectsMissingListing()
    {
        User user = createUser("missing_img_user");

        assertThrows(IllegalArgumentException.class,
                () -> listingService.attachImages(999_999L, user.getId(),
                        new MultipartFile[]{fakeImage("x.png")}));
    }

    @Test
    @DisplayName("绑定图片：空文件数组被拒绝")
    void attachImagesRejectsEmptyFiles()
    {
        User user = createUser("empty_files_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "信息", user.getId(), 1);

        assertThrows(IllegalArgumentException.class,
                () -> listingService.attachImages(listing.getId(), user.getId(), new MultipartFile[0]));
    }

    /* ============ 我的信息 ============ */

    @Test
    @DisplayName("我的信息：只返回自己的，且包含已隐藏的不含已删除的")
    void getMyListingsReturnsOwnListings()
    {
        User me = createUser("me_user");
        User other = createUser("someone_user");
        Category category = createCategory("装备");

        createListing(1, category.getId(), "我的正常信息", me.getId(), 1);
        createListing(1, category.getId(), "我的隐藏信息", me.getId(), 2);
        createListing(1, category.getId(), "我的已删除信息", me.getId(), 0);
        createListing(1, category.getId(), "别人的信息", other.getId(), 1);

        Page<ListingSummaryVO> page = listingService.getMyListings(me.getId(), 1, 10);

        assertEquals(2L, page.getTotal(), "只应看到自己的正常 + 已隐藏两条");
        for (ListingSummaryVO item : page.getRecords())
        {
            assertEquals(me.getId(), item.getUserId());
            assertTrue(item.getStatus() != 0, "已删除的信息不该出现在我的信息里");
        }
    }

    /* ============ 删除 ============ */

    @Test
    @DisplayName("删除自己的信息：软删除，status 变为 0，行仍在库里")
    void deleteMyListingSoftDeletes()
    {
        User user = createUser("delete_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "待删除信息", user.getId(), 1);

        listingService.deleteMyListing(listing.getId(), user.getId());

        Listing stored = listingMapper.selectById(listing.getId());
        assertNotNull(stored, "软删除后行应仍在库里，便于审计");
        assertEquals(0, stored.getStatus());
    }

    @Test
    @DisplayName("删除自己的信息：重复删除是幂等的，不报错")
    void deleteMyListingIsIdempotent()
    {
        User user = createUser("idem_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "重复删除", user.getId(), 1);

        listingService.deleteMyListing(listing.getId(), user.getId());
        // 第二次调用不应抛异常
        listingService.deleteMyListing(listing.getId(), user.getId());

        assertEquals(0, listingMapper.selectById(listing.getId()).getStatus());
    }

    @Test
    @DisplayName("删除他人的信息：抛出 SecurityException（越权防护）")
    void deleteMyListingRejectsNonOwner()
    {
        User owner = createUser("owner2_user");
        User other = createUser("other2_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "别人的信息", owner.getId(), 1);

        assertThrows(SecurityException.class,
                () -> listingService.deleteMyListing(listing.getId(), other.getId()));

        // 状态未被改动
        assertEquals(1, listingMapper.selectById(listing.getId()).getStatus());
    }

    @Test
    @DisplayName("删除：信息不存在时抛出 IllegalArgumentException")
    void deleteMyListingRejectsMissing()
    {
        User user = createUser("del_missing_user");
        assertThrows(IllegalArgumentException.class,
                () -> listingService.deleteMyListing(999_999L, user.getId()));
    }

    /* ============ 已售出 / 重新上架 ============ */

    @Test
    @DisplayName("标记已售出：作者本人操作成功，status=3 且写入 soldTime")
    void markSoldSetsStatusAndSoldTime()
    {
        User user = createUser("sold_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "待售出", user.getId(), 1);

        Listing updated = listingService.markSold(listing.getId(), user.getId());

        assertEquals(3, updated.getStatus());
        assertNotNull(updated.getSoldTime());

        Listing stored = listingMapper.selectById(listing.getId());
        assertEquals(3, stored.getStatus());
        assertNotNull(stored.getSoldTime());
    }

    @Test
    @DisplayName("标记已售出：重复调用是幂等的，不会刷新售出时间")
    void markSoldIsIdempotent()
    {
        User user = createUser("sold_idem_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "重复标记", user.getId(), 1);

        java.time.LocalDateTime first = listingService.markSold(listing.getId(), user.getId()).getSoldTime();
        java.time.LocalDateTime second = listingService.markSold(listing.getId(), user.getId()).getSoldTime();

        assertEquals(first, second, "幂等调用不应改写 already sold 的时间");
    }

    @Test
    @DisplayName("标记已售出：非作者操作被拒绝（越权防护）")
    void markSoldRejectsNonAuthor()
    {
        User owner = createUser("sold_owner");
        User other = createUser("sold_other");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "别人的信息", owner.getId(), 1);

        assertThrows(SecurityException.class,
                () -> listingService.markSold(listing.getId(), other.getId()));

        assertEquals(1, listingMapper.selectById(listing.getId()).getStatus(),
                "越权操作必须完全没有生效");
    }

    @Test
    @DisplayName("标记已售出：已隐藏 / 已删除的信息不能标记")
    void markSoldRejectsHiddenOrDeleted()
    {
        User user = createUser("sold_bad_status");
        Category category = createCategory("装备");
        Listing hidden = createListing(1, category.getId(), "已隐藏", user.getId(), 2);
        Listing deleted = createListing(1, category.getId(), "已删除", user.getId(), 0);

        assertThrows(IllegalArgumentException.class,
                () -> listingService.markSold(hidden.getId(), user.getId()));
        assertThrows(IllegalArgumentException.class,
                () -> listingService.markSold(deleted.getId(), user.getId()));
    }

    @Test
    @DisplayName("重新上架：status 回到 1，soldTime 清空，重复调用是幂等的")
    void unmarkSoldRestoresListing()
    {
        User user = createUser("unsold_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "已售出的信息", user.getId(), 1);

        listingService.markSold(listing.getId(), user.getId());
        Listing restored = listingService.unmarkSold(listing.getId(), user.getId());

        assertEquals(1, restored.getStatus());
        assertNull(restored.getSoldTime());

        // 本来就在售，再调一次也不报错
        Listing again = listingService.unmarkSold(listing.getId(), user.getId());
        assertEquals(1, again.getStatus());
        assertNull(again.getSoldTime());
    }

    @Test
    @DisplayName("已售出：公开列表看不到，但详情页仍可访问，作者自己的列表也看得到")
    void soldListingIsHiddenFromPublicListButDetailRemains()
    {
        User user = createUser("sold_visibility");
        Category category = createCategory("装备");
        createListing(1, category.getId(), "在售信息", user.getId(), 1);
        Listing sold = createListing(1, category.getId(), "已售出信息", user.getId(), 1);

        listingService.markSold(sold.getId(), user.getId());

        Page<ListingSummaryVO> publicPage = listingService.pageListings(null, null, null, 1, 10);
        assertEquals(1L, publicPage.getTotal(), "公开列表只应剩在售的那一条");
        assertEquals("在售信息", publicPage.getRecords().get(0).getTitle());

        // 详情仍可访问：从收藏夹/历史链接点进来不能直接 404
        ListingDetailVO detail = listingService.getDetailById(sold.getId());
        assertNotNull(detail);
        assertEquals(3, detail.getStatus());
        assertNotNull(detail.getSoldTime());
        assertNull(detail.getContact(), "已售出后详情接口不再下发联系方式");

        // 作者在"我的信息"里看得到，才能重新上架或删除
        Page<ListingSummaryVO> myPage = listingService.getMyListings(user.getId(), 1, 10);
        assertEquals(2L, myPage.getTotal());
        assertTrue(myPage.getRecords().stream().anyMatch(item -> item.getStatus() == 3));
    }

    @Test
    @DisplayName("已售出：收藏夹里仍然保留，并用 status=3 标出")
    void soldListingRemainsInFavorites()
    {
        User owner = createUser("sold_fav_owner");
        User fan = createUser("sold_fav_fan");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "收藏后售出", owner.getId(), 1);

        listingService.addFavorite(listing.getId(), fan.getId());
        listingService.markSold(listing.getId(), owner.getId());

        Page<ListingSummaryVO> favorites = listingService.getMyFavorites(fan.getId(), 1, 10);
        assertEquals(1L, favorites.getTotal());
        assertEquals(3, favorites.getRecords().get(0).getStatus());
    }

    /* ============ 管理员操作 ============ */

    @Test
    @DisplayName("管理员查询：能看到全部状态的信息，并支持按状态筛选")
    void getAllListingsSupportsStatusFilter()
    {
        User user = createUser("admin_query_user");
        Category category = createCategory("装备");

        createListing(1, category.getId(), "正常", user.getId(), 1);
        createListing(1, category.getId(), "隐藏", user.getId(), 2);
        createListing(1, category.getId(), "删除", user.getId(), 0);

        Page<ListingSummaryVO> all = listingService.getAllListings(null, null, null, null, null, 1, 10);
        assertEquals(3L, all.getTotal());

        Page<ListingSummaryVO> hidden = listingService.getAllListings(null, null, 2, null, null, 1, 10);
        assertEquals(1L, hidden.getTotal());
        assertEquals("隐藏", hidden.getRecords().get(0).getTitle());
    }

    @Test
    @DisplayName("管理员隐藏：status 变为 2，重复隐藏是幂等的")
    void hideListingSetsStatusToTwo()
    {
        User user = createUser("hide_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "待隐藏", user.getId(), 1);

        listingService.hideListing(listing.getId());
        assertEquals(2, listingMapper.selectById(listing.getId()).getStatus());

        // 幂等
        listingService.hideListing(listing.getId());
        assertEquals(2, listingMapper.selectById(listing.getId()).getStatus());
    }

    @Test
    @DisplayName("管理员物理删除：行从数据库消失")
    void physicalDeleteRemovesRow()
    {
        User user = createUser("pdel_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "待物理删除", user.getId(), 1);

        listingService.physicalDelete(listing.getId());

        assertNull(listingMapper.selectById(listing.getId()));
    }

    @Test
    @DisplayName("管理员隐藏 / 物理删除：信息不存在时抛出 IllegalArgumentException")
    void adminOpsRejectMissingListing()
    {
        assertThrows(IllegalArgumentException.class, () -> listingService.hideListing(999_999L));
        assertThrows(IllegalArgumentException.class, () -> listingService.physicalDelete(999_999L));
    }

    @Test
    @DisplayName("隐藏后公开列表查不到，但作者自己的列表里还能看到")
    void hiddenListingIsInvisiblePublicly()
    {
        User user = createUser("hidden_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "被隐藏", user.getId(), 1);

        listingService.hideListing(listing.getId());

        Page<ListingSummaryVO> publicPage = listingService.pageListings(null, null, null, 1, 10);
        assertEquals(0L, publicPage.getTotal());

        Page<ListingSummaryVO> myPage = listingService.getMyListings(user.getId(), 1, 10);
        assertEquals(1L, myPage.getTotal());
        assertFalse(myPage.getRecords().isEmpty());
    }

    /* ============ 列表视图组装（T083） ============ */

    @Test
    @DisplayName("列表：每条都带上分类名和发布者昵称")
    void pageListingsEnrichesCategoryNameAndPublisherNickname()
    {
        User user = createUser("enrich_user");
        Category category = createCategory("宠物装备");
        createListing(1, category.getId(), "带 enriched 字段的信息", user.getId(), 1);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 10);

        ListingSummaryVO vo = page.getRecords().get(0);
        assertEquals("宠物装备", vo.getCategoryName(), "应带上分类名");
        assertEquals("enrich_user的昵称", vo.getUserNickname(), "应带上发布者昵称");
        assertEquals(category.getId(), vo.getCategoryId());
        assertEquals(user.getId(), vo.getUserId());
    }

    @Test
    @DisplayName("列表：图片被解析成数组")
    void pageListingsParsesImagesIntoArray()
    {
        User user = createUser("img_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "多图信息", user.getId(), 1);
        listing.setImages("/uploads/a.jpg,/uploads/b.jpg");
        listingMapper.updateById(listing);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 10);

        ListingSummaryVO vo = page.getRecords().get(0);
        assertEquals(List.of("/uploads/a.jpg", "/uploads/b.jpg"), vo.getImages());
    }

    @Test
    @DisplayName("公开列表：不返回联系方式（详情页才展示）")
    void publicListOmitsContact()
    {
        User user = createUser("nocontact_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "公开信息", user.getId(), 1);
        listing.setContact("qq-public-123");
        listingMapper.updateById(listing);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 10);

        assertNull(page.getRecords().get(0).getContact(),
                "公开列表不应泄露联系方式，否则详情页的折叠按钮形同虚设");
    }

    @Test
    @DisplayName("我的发布：返回联系方式（本人本来就有权看）")
    void myListingsIncludesContact()
    {
        User user = createUser("mycontact_user");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "我的信息", user.getId(), 1);
        listing.setContact("qq-mine-456");
        listingMapper.updateById(listing);

        Page<ListingSummaryVO> page = listingService.getMyListings(user.getId(), 1, 10);

        assertEquals("qq-mine-456", page.getRecords().get(0).getContact());
    }

    @Test
    @DisplayName("列表：发布者昵称为空时回退为用户名")
    void pageListingsFallsBackToUsernameWhenNicknameBlank()
    {
        User user = createUser("blanknick_user");
        // 注意：MyBatis-Plus 的 updateById 会跳过 null 字段，所以这里用空字符串而不是 null
        user.setNickname("");
        userMapper.updateById(user);

        Category category = createCategory("装备");
        createListing(1, category.getId(), "回退测试", user.getId(), 1);

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 10);

        assertEquals("blanknick_user", page.getRecords().get(0).getUserNickname());
    }

    @Test
    @DisplayName("列表：分类或发布者不存在时退化为未分类 / 匿名玩家，不抛异常")
    void pageListingsDegradesWhenRelatedRowsMissing()
    {
        User user = createUser("orphan_user");
        Category category = createCategory("将被删除的分类");
        createListing(1, category.getId(), "孤儿信息", user.getId(), 1);

        // 制造孤儿数据：listing 还在，但它的分类和发布者都没了。
        // 正常业务路径下不会发生（生产建表里 user_id 是 ON DELETE CASCADE，
        // category_id 是 ON DELETE RESTRICT），这里模拟的是历史脏数据。
        // 测试用的 H2 脚本没有建外键，所以删得动（见 schema-h2.sql 里的说明）。
        categoryMapper.deleteById(category.getId());
        userMapper.deleteById(user.getId());

        Page<ListingSummaryVO> page = listingService.pageListings(null, null, null, 1, 10);

        ListingSummaryVO vo = page.getRecords().get(0);
        assertEquals("未分类", vo.getCategoryName());
        assertEquals("匿名玩家", vo.getUserNickname());
    }

    /* ============ 编辑信息 ============ */

    @Test
    @DisplayName("编辑：作者本人可以改标题、描述、价格、联系方式")
    void updateListingByAuthorSucceeds()
    {
        User user = createUser("edit_owner");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "原标题", user.getId(), 1);

        ListingRequest req = listingRequest(1, category.getId(), "新标题", "新的详细描述内容");
        req.setPrice(new BigDecimal("888.00"));
        req.setContact("wx-new-contact");

        listingService.updateMyListing(listing.getId(), user.getId(), req);

        Listing saved = listingMapper.selectById(listing.getId());
        assertEquals("新标题", saved.getTitle());
        assertEquals("新的详细描述内容", saved.getDescription());
        assertEquals(0, new BigDecimal("888.00").compareTo(saved.getPrice()));
        assertEquals("wx-new-contact", saved.getContact());
    }

    @Test
    @DisplayName("编辑：把账号字段清空时，库里真的是 NULL（不会被 updateById 跳过）")
    void updateListingClearsAccountFieldsToNull()
    {
        User user = createUser("edit_clear");
        Category category = createCategory("游戏账号");
        Listing listing = createListing(1, category.getId(), "账号信息", user.getId(), 1);
        listing.setServerName("华夏一区");
        listing.setAccountLevel(85);
        listing.setCharacterName("某某");
        listingMapper.updateById(listing);

        // 改成普通分类，三个账号字段都不传（= null）
        Category normal = createCategory("装备");
        ListingRequest req = listingRequest(1, normal.getId(), "改成装备了", "不再需要账号字段");

        listingService.updateMyListing(listing.getId(), user.getId(), req);

        Listing saved = listingMapper.selectById(listing.getId());
        // 这条是这次编辑功能的关键回归：
        // 用 updateById 的话这里会保留旧值，用户会以为"清空没生效"
        assertNull(saved.getServerName(), "服务器名应被清成 NULL");
        assertNull(saved.getAccountLevel(), "等级应被清成 NULL");
        assertNull(saved.getCharacterName(), "角色名应被清成 NULL");
    }

    @Test
    @DisplayName("编辑：images 传 null 时保留原有图片")
    void updateListingKeepsImagesWhenNull()
    {
        User user = createUser("edit_keepimg");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "有图信息", user.getId(), 1);
        listing.setImages("/uploads/listings/a.jpg");
        listingMapper.updateById(listing);

        ListingRequest req = listingRequest(1, category.getId(), "改个标题", "描述内容不变");
        req.setImages(null);

        listingService.updateMyListing(listing.getId(), user.getId(), req);

        assertEquals("/uploads/listings/a.jpg", listingMapper.selectById(listing.getId()).getImages());
    }

    @Test
    @DisplayName("编辑：images 传具体值时整体替换（编辑页据此删除图片）")
    void updateListingReplacesImagesWhenProvided()
    {
        User user = createUser("edit_replimg");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "两张图", user.getId(), 1);
        listing.setImages("/uploads/listings/a.jpg,/uploads/listings/b.jpg");
        listingMapper.updateById(listing);

        ListingRequest req = listingRequest(1, category.getId(), "只剩一张", "删掉了一张图");
        req.setImages("/uploads/listings/b.jpg");

        listingService.updateMyListing(listing.getId(), user.getId(), req);

        assertEquals("/uploads/listings/b.jpg", listingMapper.selectById(listing.getId()).getImages());
    }

    @Test
    @DisplayName("编辑：不是作者本人 → SecurityException（防 IDOR 越权）")
    void updateListingByOtherUserIsRejected()
    {
        User owner = createUser("edit_owner2");
        User intruder = createUser("edit_intruder");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "别人的信息", owner.getId(), 1);

        ListingRequest req = listingRequest(1, category.getId(), "我要改了你", "越权尝试");

        assertThrows(SecurityException.class,
                () -> listingService.updateMyListing(listing.getId(), intruder.getId(), req));

        assertEquals("别人的信息", listingMapper.selectById(listing.getId()).getTitle(),
                "越权修改必须完全没生效");
    }

    @Test
    @DisplayName("编辑：已隐藏或已删除的信息不能编辑")
    void updateListingRejectsNonNormalStatus()
    {
        User user = createUser("edit_status");
        Category category = createCategory("装备");

        Listing hidden = createListing(1, category.getId(), "被隐藏的", user.getId(), 2);
        Listing deleted = createListing(1, category.getId(), "已删除的", user.getId(), 0);

        ListingRequest req = listingRequest(1, category.getId(), "试图修改", "试图修改已下架内容");

        assertThrows(IllegalArgumentException.class,
                () -> listingService.updateMyListing(hidden.getId(), user.getId(), req));
        assertThrows(IllegalArgumentException.class,
                () -> listingService.updateMyListing(deleted.getId(), user.getId(), req));
    }

    @Test
    @DisplayName("编辑：信息不存在 → IllegalArgumentException")
    void updateListingRejectsMissingListing()
    {
        ListingRequest req = listingRequest(1, 1L, "改不存在的东西", "随便写点什么");

        assertThrows(IllegalArgumentException.class,
                () -> listingService.updateMyListing(999_999L, 1L, req));
    }

    @Test
    @DisplayName("编辑：分类不存在或已停用 → IllegalArgumentException")
    void updateListingRejectsInvalidCategory()
    {
        User user = createUser("edit_badcat");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "原标题", user.getId(), 1);

        ListingRequest req = listingRequest(1, 999_999L, "换到不存在的分类", "描述要够长");

        assertThrows(IllegalArgumentException.class,
                () -> listingService.updateMyListing(listing.getId(), user.getId(), req));
    }

    @Test
    @DisplayName("编辑：不会动 status 和 userId（这两项不进 DTO，客户端改不了）")
    void updateListingKeepsStatusAndOwner()
    {
        User user = createUser("edit_immutable");
        Category category = createCategory("装备");
        Listing listing = createListing(1, category.getId(), "原标题", user.getId(), 1);

        ListingRequest req = listingRequest(1, category.getId(), "换了标题", "描述内容也换了");

        listingService.updateMyListing(listing.getId(), user.getId(), req);

        Listing saved = listingMapper.selectById(listing.getId());
        assertEquals(1, saved.getStatus(), "编辑不应该改变状态");
        assertEquals(user.getId(), saved.getUserId(), "编辑不应该改变发布者");
        assertNotNull(saved.getCreateTime(), "创建时间应保留");
    }
}
