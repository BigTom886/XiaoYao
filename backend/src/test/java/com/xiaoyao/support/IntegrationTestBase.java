package com.xiaoyao.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.ListingFavorite;
import com.xiaoyao.entity.User;
import com.xiaoyao.mapper.CategoryMapper;
import com.xiaoyao.mapper.ListingFavoriteMapper;
import com.xiaoyao.mapper.ListingMapper;
import com.xiaoyao.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.mock.web.MockHttpSession;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 集成测试基类
 *
 * 统一处理三件在每个测试类里都要重复做的事情：
 *   1. 启动 Spring 容器（test profile → H2 内存库）
 *   2. 准备测试数据（用户 / 分类 / 信息）
 *   3. 提供"登录后拿到会话"的辅助方法
 *
 * 事务与数据隔离：
 *   类上的 @Transactional 让每个测试方法跑在一个事务里，方法结束后自动回滚，
 *   因此测试之间互不干扰，也不需要手动清表。
 *   注意：MockMvc 发出的请求在同一线程里执行，会加入这个事务，
 *   所以 Controller 里读到的就是本测试刚插入的未提交数据。
 */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
public abstract class IntegrationTestBase
{

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected UserMapper userMapper;

    @Autowired
    protected CategoryMapper categoryMapper;

    @Autowired
    protected ListingMapper listingMapper;

    @Autowired
    protected ListingFavoriteMapper listingFavoriteMapper;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @BeforeEach
    void clearSession()
    {
        // 每个测试开始前清掉上一轮可能残留的登录态（同一线程复用 SecurityContextHolder）
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    /* ============ 测试数据构造 ============ */

    /**
     * 创建一个用户
     *
     * @param username   用户名
     * @param rawPassword 明文密码（内部会 BCrypt 加密后入库）
     * @param role       0-普通用户，1-管理员
     */
    protected User createUser(String username, String rawPassword, Integer role)
    {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setNickname(username + "的昵称");
        user.setContact("contact-" + username);
        user.setRole(role);
        user.setStatus(1);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        userMapper.insert(user);
        return user;
    }

    /**
     * 创建一个普通用户（role=0）
     */
    protected User createUser(String username)
    {
        return createUser(username, "password123", 0);
    }

    /**
     * 创建一个分类
     */
    protected Category createCategory(String name)
    {
        Category category = new Category();
        category.setName(name);
        category.setIcon("icon-" + name);
        category.setSortOrder(1);
        category.setStatus(1);
        category.setCreateTime(LocalDateTime.now());
        category.setUpdateTime(LocalDateTime.now());
        categoryMapper.insert(category);
        return category;
    }

    /**
     * 创建一条信息（售卖/求购）
     *
     * @param type       1-售卖，2-求购
     * @param categoryId 分类 ID
     * @param title      标题
     * @param userId     发布者 ID
     * @param status     状态：0-已删除，1-正常，2-已隐藏，3-已售出
     */
    protected Listing createListing(Integer type, Long categoryId, String title, Long userId, Integer status)
    {
        Listing listing = new Listing();
        listing.setType(type);
        listing.setCategoryId(categoryId);
        listing.setTitle(title);
        listing.setDescription("这是 " + title + " 的详细描述");
        listing.setPrice(new BigDecimal("100.00"));
        listing.setContact("qq-123456");
        listing.setUserId(userId);
        listing.setStatus(status);
        // 浏览量显式写 0：数据库有 DEFAULT 0，写出来更确定，
        // 也让"浏览量断言"不受插入路径差异影响
        listing.setViewCount(0);
        listing.setCreateTime(LocalDateTime.now());
        listing.setUpdateTime(LocalDateTime.now());
        listingMapper.insert(listing);
        return listing;
    }

    /**
     * 造一条收藏记录
     *
     * @param user    收藏人
     * @param listing 被收藏的信息
     */
    protected ListingFavorite createFavorite(User user, Listing listing)
    {
        ListingFavorite favorite = new ListingFavorite();
        favorite.setUserId(user.getId());
        favorite.setListingId(listing.getId());
        favorite.setCreateTime(LocalDateTime.now());
        listingFavoriteMapper.insert(favorite);
        return favorite;
    }

    /* ============ 登录辅助 ============ */

    /**
     * 以指定用户身份登录，返回携带认证信息的会话
     *
     * 走的是真实的 POST /api/auth/login 接口，而不是手工塞 SecurityContext，
     * 这样能同时验证"登录接口确实把 SecurityContext 写进了 Session"这条链路。
     */
    protected MockHttpSession loginAs(String username, String rawPassword) throws Exception
    {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", rawPassword))))
                .andExpect(status().isOk())
                .andReturn();

        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
