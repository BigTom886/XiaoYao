package com.xiaoyao.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.dto.FavoriteCountDTO;
import com.xiaoyao.dto.ListingRequest;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.ListingFavorite;
import com.xiaoyao.entity.User;
import com.xiaoyao.enums.ListingSort;
import com.xiaoyao.mapper.CategoryMapper;
import com.xiaoyao.mapper.ListingFavoriteMapper;
import com.xiaoyao.mapper.ListingMapper;
import com.xiaoyao.mapper.UserMapper;
import com.xiaoyao.vo.ListingDetailVO;
import com.xiaoyao.vo.ListingSummaryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 信息（售卖/求购）业务服务
 *
 * 提供公开浏览接口：分页查询、按类型/分类筛选、关键词搜索、详情查询。
 *
 * 关键词搜索用的是 MySQL 的 LIKE '%kw%'，走不了索引（idx_title 只能服务前缀匹配），
 * 数据量上万后应该换全文索引（MySQL FULLTEXT）或 Elasticsearch。
 */
// @Service：Spring 注解，标识这是一个业务服务类
@Service
// @RequiredArgsConstructor：Lombok 注解，为所有 final 字段生成构造函数，用于依赖注入
@RequiredArgsConstructor
public class ListingService
{

    private final ListingMapper listingMapper;

    /**
     * 收藏 Mapper：收藏数统计、"我收藏了哪些"、"我的收藏"分页
     */
    private final ListingFavoriteMapper listingFavoriteMapper;

    /**
     * 校验分类是否存在 & 启用中
     * CategoryMapper 已经在 T012 建好
     */
    private final CategoryMapper categoryMapper;

    /**
     * 用户 Mapper：详情页需要展示发布者昵称
     */
    private final UserMapper userMapper;

    /**
     * 用户服务：复用"昵称优先、回退用户名"的展示名逻辑。
     * 这里不再自己写一份 —— 列表、详情、用户主页三处必须口径一致，
     * 否则会出现同一用户在某个页面叫"匿名玩家"、在另一个页面是空字符串。
     */
    private final UserService userService;

    /**
     * 图片文件存储服务（T039 建好）
     * 负责把 MultipartFile 落地到磁盘并返回可访问的 URL
     */
    private final FileStorageService fileStorageService;

    /**
     * 单条 Listing 最多绑定的图片数
     * 与 T042 的前端表单约束保持一致
     */
    private static final int MAX_IMAGES_PER_LISTING = 5;

    /**
     * 状态：已售出
     *
     * 其余取值：0-已删除, 1-正常, 2-已隐藏。
     * 已售出的信息不出现在公开列表里，但详情页仍可访问（显示"已售出"）。
     */
    private static final int STATUS_SOLD = 3;

    /**
     * 分页查询公开信息
     *
     * @param type       类型筛选（1-售卖, 2-求购），null 表示不筛选
     * @param categoryId 分类筛选，null 表示不筛选
     * @param keyword    关键词，模糊匹配标题和描述，为空表示不筛选
     * @param page       页码（从 1 开始）
     * @param size       每页条数
     * @return 列表视图对象；每条都带上了分类名与发布者昵称（批量补齐，非 N+1）
     */
    public Page<ListingSummaryVO> pageListings(Integer type, Long categoryId, String keyword, int page, int size)
    {
        // 旧签名保留：等价于"未登录视角 + 默认排序"。
        // 不用重载直接改签名的话，十几处测试调用点会全部编译不过。
        return pageListings(type, categoryId, keyword, null, null, page, size);
    }

    /**
     * 分页查询公开信息（带当前用户视角与排序方式）
     *
     * @param type          类型筛选（1-售卖, 2-求购），null 表示不筛选
     * @param categoryId    分类筛选，null 表示不筛选
     * @param keyword       关键词，模糊匹配标题和描述，为空表示不筛选
     * @param currentUserId 当前登录用户 ID，null 表示未登录。
     *                      用来标出"这条信息我已经收藏了"；未登录时该字段整体不出现
     * @param sort          排序方式（latest / hot），null 表示默认按时间倒序
     * @param page          页码（从 1 开始）
     * @param size          每页条数
     * @return 列表视图对象；每条都带上了分类名与发布者昵称（批量补齐，非 N+1）
     */
    public Page<ListingSummaryVO> pageListings(Integer type, Long categoryId, String keyword,
                                                Long currentUserId, String sort, int page, int size)
    {
        // Page：MyBatis-Plus 提供的分页对象，构造时传入页码和每页大小
        Page<Listing> pageParam = new Page<>(page, size);

        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        // 只查正常状态（排除已删除、已隐藏）
        wrapper.eq("status", 1);

        // 可选筛选：type
        if (type != null)
        {
            wrapper.eq("type", type);
        }
        // 可选筛选：category_id
        if (categoryId != null)
        {
            wrapper.eq("category_id", categoryId);
        }
        // 可选筛选：关键词（模糊匹配 title 或 description）
        // StringUtils.hasText：Spring 工具方法，等价于 keyword != null && !keyword.trim().isEmpty()
        if (StringUtils.hasText(keyword))
        {
            // .and(w -> ...) 生成括号分组：WHERE (title LIKE ? OR description LIKE ?)
            wrapper.and(w -> w.like("title", keyword).or().like("description", keyword));
        }

        // 排序：枚举白名单，客户端传什么都不会拼进 SQL 字符串
        applySort(wrapper, ListingSort.from(sort));

        // selectPage：MyBatis-Plus 分页查询方法，会自动加 LIMIT，并额外查一次总数
        Page<Listing> entityPage = listingMapper.selectPage(pageParam, wrapper);
        // 公开列表不带联系方式（详见 ListingSummaryVO.contact 的说明）
        return fillSummaries(entityPage, false, currentUserId);
    }

    /**
     * 排序
     *
     * 热度 = 浏览量，不掺收藏数。
     * 掺了收藏数就得 JOIN listing_favorite 排序，排序键变成表达式而非索引列，
     * MySQL 只能 filesort，offset 再大还要线性扫过全部命中行才能丢弃 ——
     * 这会把"每页恒定 SQL"的设计搅浑。收藏数照常展示，只是不参与排序。
     *
     * 第二排序键统一用 id：
     *   - 稳定性：只用 view_count 时并列的行会在两页之间换位置（翻页会漏/重）
     *   - 不破坏索引：InnoDB 的二级索引末尾隐式带着主键 id，
     *     所以 (status, view_count) 实际等价于 (status, view_count, id)，
     *     ORDER BY view_count DESC, id DESC 依然走索引、依然不用 filesort
     */
    private void applySort(QueryWrapper<Listing> wrapper, ListingSort sort)
    {
        if (sort == ListingSort.HOT)
        {
            wrapper.orderByDesc("view_count").orderByDesc("id");
        }
        else
        {
            wrapper.orderByDesc("create_time").orderByDesc("id");
        }
    }

    // ================== 列表视图组装 ==================

    /**
     * 把 Entity 分页结果转成 Summary VO 分页结果
     *
     * @param entityPage     原始分页结果
     * @param includeContact 是否返回联系方式：
     *                       公开列表传 false（联系方式属于隐私，详情页才展示）；
     *                       "我的发布"和管理后台传 true（本人 / 管理员本来就有权看）
     */
    private Page<ListingSummaryVO> fillSummaries(Page<Listing> entityPage, boolean includeContact)
    {
        return fillSummaries(entityPage, includeContact, null);
    }

    /**
     * 把 Entity 分页结果转成 Summary VO 分页结果（带当前用户视角）
     *
     * @param entityPage     原始分页结果
     * @param includeContact 是否返回联系方式：
     *                       公开列表传 false（联系方式属于隐私，详情页才展示）；
     *                       "我的发布"和管理后台传 true（本人 / 管理员本来就有权看）
     * @param currentUserId  当前登录用户 ID，null 表示未登录
     */
    private Page<ListingSummaryVO> fillSummaries(Page<Listing> entityPage, boolean includeContact,
                                                  Long currentUserId)
    {
        Page<ListingSummaryVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize());
        voPage.setTotal(entityPage.getTotal());
        voPage.setRecords(toSummaries(entityPage.getRecords(), includeContact, currentUserId));
        return voPage;
    }

    /**
     * 把单条 Entity 转成 Summary VO（发布成功后回填给前端用）
     */
    public ListingSummaryVO toSummary(Listing listing)
    {
        return toSummary(listing, null);
    }

    /**
     * 把单条 Entity 转成 Summary VO（发布成功后回填给前端用）
     *
     * 复用 toSummaries 的批量补齐逻辑，保证"新建成功"和"列表里看到的"字段结构一致，
     * 前端不用为两种来源写两套解析逻辑。
     *
     * @param listing        信息实体
     * @param currentUserId  当前登录用户 ID（用来标出是否已收藏），null 表示未登录
     */
    public ListingSummaryVO toSummary(Listing listing, Long currentUserId)
    {
        if (listing == null)
        {
            return null;
        }
        // 发布者是自己，联系方式照常返回
        return toSummaries(Collections.singletonList(listing), true, currentUserId).get(0);
    }

    /**
     * 把一批 Entity 转成 Summary VO，并补齐分类名与发布者昵称
     */
    private List<ListingSummaryVO> toSummaries(List<Listing> listings, boolean includeContact)
    {
        return toSummaries(listings, includeContact, null);
    }

    /**
     * 把一批 Entity 转成 Summary VO，并补齐分类名、发布者昵称、浏览量与收藏信息
     *
     * 性能要点（本项目 T083 的核心）：
     *   分类名和昵称都不在 listing 表里，朴素写法是"遍历每条记录 selectById 一次"，
     *   也就是 N+1 查询 —— 一页 10 条就是 1 + 10 + 10 = 21 条 SQL。
     *   这里改成先收集本页涉及的 id 集合，再用 selectBatchIds 一次性捞回来，
     *   查询次数恒为 3（1 条列表 + 1 条分类 + 1 条用户），与页大小无关。
     *
     *   收藏信息同理，走批量聚合：收藏数一次 GROUP BY、
     *   "我收藏了哪些"一次 IN 查询，Mapper 调用数从 3 变成 4（未登录）/ 5（已登录），
     *   但依然是**恒定**的，与页大小无关。
     *
     * @param currentUserId 当前登录用户 ID，null 表示未登录。
     *                      未登录时 favorited 字段整体不出现（见 ListingSummaryVO 的说明）
     */
    private List<ListingSummaryVO> toSummaries(List<Listing> listings, boolean includeContact,
                                                Long currentUserId)
    {
        if (listings == null || listings.isEmpty())
        {
            return new ArrayList<>();
        }

        Map<Long, String> categoryNames = loadCategoryNames(listings);
        Map<Long, String> publisherNames = loadPublisherNames(listings);
        Map<Long, Integer> favoriteCounts = loadFavoriteCounts(listings);
        Set<Long> favoritedIds = loadFavoritedIds(listings, currentUserId);

        List<ListingSummaryVO> result = new ArrayList<>(listings.size());
        for (Listing listing : listings)
        {
            ListingSummaryVO vo = new ListingSummaryVO();
            vo.setId(listing.getId());
            vo.setUserId(listing.getUserId());
            vo.setType(listing.getType());
            vo.setCategoryId(listing.getCategoryId());
            vo.setTitle(listing.getTitle());
            vo.setDescription(listing.getDescription());
            vo.setPrice(listing.getPrice());
            vo.setImages(parseImages(listing.getImages()));
            vo.setServerName(listing.getServerName());
            vo.setAccountLevel(listing.getAccountLevel());
            vo.setCharacterName(listing.getCharacterName());
            vo.setStatus(listing.getStatus());
            vo.setSoldTime(listing.getSoldTime());
            vo.setCreateTime(listing.getCreateTime());
            vo.setUpdateTime(listing.getUpdateTime());

            // 分类可能已被管理员停用/删除，取不到就退化成"未分类"而不是抛异常
            vo.setCategoryName(categoryNames.getOrDefault(listing.getCategoryId(), "未分类"));
            // 发布者可能已被注销，取不到就退化成"匿名玩家"
            vo.setUserNickname(publisherNames.getOrDefault(listing.getUserId(), "匿名玩家"));
            // 联系方式按调用场景决定是否返回
            vo.setContact(includeContact ? listing.getContact() : null);

            // 浏览量：实体里是 null（老数据/未刷新的行）时按 0 处理，绝不返回 null
            vo.setViewCount(listing.getViewCount() == null ? 0 : listing.getViewCount());
            // 收藏数：没被收藏过就是 0
            vo.setFavoriteCount(favoriteCounts.getOrDefault(listing.getId(), 0));
            // 三态：null=未登录（键不出现）/ false=已登录未收藏 / true=已收藏
            vo.setFavorited(currentUserId == null ? null : favoritedIds.contains(listing.getId()));

            result.add(vo);
        }
        return result;
    }

    /**
     * 批量统计收藏数：信息 ID → 被收藏次数
     * 空集合直接返回空 Map，避免生成非法的 {@code IN ()} SQL
     */
    private Map<Long, Integer> loadFavoriteCounts(List<Listing> listings)
    {
        Map<Long, Integer> counts = new HashMap<>();
        if (listings == null || listings.isEmpty())
        {
            return counts;
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Listing listing : listings)
        {
            if (listing.getId() != null)
            {
                ids.add(listing.getId());
            }
        }
        if (ids.isEmpty())
        {
            return counts;
        }
        for (FavoriteCountDTO dto : listingFavoriteMapper.countByListingIds(ids))
        {
            counts.put(dto.getListingId(),
                    dto.getFavoriteCount() == null ? 0 : dto.getFavoriteCount().intValue());
        }
        return counts;
    }

    /**
     * 批量查"当前用户收藏了哪些信息"
     *
     * 未登录时**连 SQL 都不发** —— 游客没有"我收藏了哪些"这回事，
     * 多发一条查询纯属浪费。
     */
    private Set<Long> loadFavoritedIds(List<Listing> listings, Long currentUserId)
    {
        Set<Long> favoritedIds = new HashSet<>();
        if (currentUserId == null || listings == null || listings.isEmpty())
        {
            return favoritedIds;
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Listing listing : listings)
        {
            if (listing.getId() != null)
            {
                ids.add(listing.getId());
            }
        }
        if (ids.isEmpty())
        {
            return favoritedIds;
        }
        favoritedIds.addAll(listingFavoriteMapper.selectFavoritedListingIds(currentUserId, ids));
        return favoritedIds;
    }

    /**
     * 批量查分类名：categoryId → 分类名
     * 空集合直接返回空 Map，避免生成非法的 {@code IN ()} SQL
     */
    private Map<Long, String> loadCategoryNames(List<Listing> listings)
    {
        Set<Long> ids = new LinkedHashSet<>();
        for (Listing listing : listings)
        {
            if (listing.getCategoryId() != null)
            {
                ids.add(listing.getCategoryId());
            }
        }
        Map<Long, String> names = new HashMap<>();
        if (ids.isEmpty())
        {
            return names;
        }
        for (Category category : categoryMapper.selectBatchIds(ids))
        {
            names.put(category.getId(), category.getName());
        }
        return names;
    }

    /**
     * 批量查发布者昵称：userId → 昵称（昵称为空时回退为用户名）
     * 同样，空集合直接返回空 Map
     */
    private Map<Long, String> loadPublisherNames(List<Listing> listings)
    {
        Set<Long> ids = new LinkedHashSet<>();
        for (Listing listing : listings)
        {
            if (listing.getUserId() != null)
            {
                ids.add(listing.getUserId());
            }
        }
        Map<Long, String> names = new HashMap<>();
        if (ids.isEmpty())
        {
            return names;
        }
        for (User user : userMapper.selectBatchIds(ids))
        {
            names.put(user.getId(), userService.displayName(user));
        }
        return names;
    }

    /**
     * 根据 ID 查询信息详情
     *
     * 可见状态：1-正常、3-已售出。
     * 已删除(0)和已隐藏(2)对公众不可见，返回 null；
     * 已售出的信息保留详情页，避免买家从收藏夹点进来看到 404。
     */
    public Listing getById(Long id)
    {
        Listing listing = listingMapper.selectById(id);
        if (listing != null && (Integer.valueOf(0).equals(listing.getStatus())
                || Integer.valueOf(2).equals(listing.getStatus())))
        {
            return null;
        }
        return listing;
    }

    /**
     * 查询信息详情（含分类名、发布者昵称、图片数组）
     *
     * 与 getById 的区别：
     *   - getById 返回原始 Entity，images 是逗号分隔的存储字符串
     *   - 本方法返回 ListingDetailVO，images 已解析成数组，并补齐 categoryName / userNickname
     *
     * 状态过滤规则与 getById 一致：已删除(0)和已隐藏(2)的信息对公众不可见，返回 null
     *
     * 旧签名保留（等价于"未登录视角"），带当前用户的版本见下面的重载
     */
    public ListingDetailVO getDetailById(Long id)
    {
        return getDetailById(id, null);
    }

    /**
     * 查询信息详情（含分类名、发布者昵称、图片数组、浏览量与收藏信息）
     *
     * @param id            信息 ID
     * @param currentUserId 当前登录用户 ID，null 表示未登录
     * @return 详情视图对象；信息不存在或不可见时返回 null
     */
    public ListingDetailVO getDetailById(Long id, Long currentUserId)
    {
        Listing listing = getById(id);
        if (listing == null)
        {
            return null;
        }

        ListingDetailVO vo = new ListingDetailVO();
        vo.setId(listing.getId());
        vo.setType(listing.getType());
        vo.setCategoryId(listing.getCategoryId());
        vo.setTitle(listing.getTitle());
        vo.setDescription(listing.getDescription());
        vo.setPrice(listing.getPrice());
        // 已售出后不再下发联系方式：前端会明确显示"联系方式已隐藏"，
        // 接口层保持一致，避免出现"页面上藏了、JSON 里还能拿到"的矛盾。
        vo.setContact(listing.getStatus() != null && listing.getStatus() == STATUS_SOLD
                ? null : listing.getContact());
        vo.setServerName(listing.getServerName());
        vo.setAccountLevel(listing.getAccountLevel());
        vo.setCharacterName(listing.getCharacterName());
        vo.setUserId(listing.getUserId());
        vo.setStatus(listing.getStatus());
        vo.setSoldTime(listing.getSoldTime());
        vo.setCreateTime(listing.getCreateTime());
        vo.setUpdateTime(listing.getUpdateTime());

        // 图片：存储格式是逗号分隔字符串，这里解析成数组供前端直接遍历
        vo.setImages(parseImages(listing.getImages()));

        // 分类名：分类可能被管理员删掉，查不到就退化成"未分类"而不是抛异常
        Category category = listing.getCategoryId() == null
                ? null
                : categoryMapper.selectById(listing.getCategoryId());
        vo.setCategoryName(category != null ? category.getName() : "未分类");

        // 发布者昵称：用户可能已被注销，查不到就退化成"匿名玩家"（兜底逻辑与列表接口共用）
        User publisher = listing.getUserId() == null
                ? null
                : userMapper.selectById(listing.getUserId());
        vo.setUserNickname(userService.displayName(publisher));
        vo.setUserCreateTime(publisher == null ? null : publisher.getCreateTime());

        // 浏览量 / 收藏数 / 我是否收藏了它
        // 这里只有一条信息，走的还是同一套批量辅助方法（单元素集合），
        // 避免"列表用一套、详情用另一套"的口径分裂
        List<Listing> single = Collections.singletonList(listing);
        vo.setViewCount(listing.getViewCount() == null ? 0 : listing.getViewCount());
        vo.setFavoriteCount(loadFavoriteCounts(single).getOrDefault(listing.getId(), 0));
        vo.setFavorited(currentUserId == null
                ? null
                : loadFavoritedIds(single, currentUserId).contains(listing.getId()));

        return vo;
    }

    /**
     * 创建信息（售卖或求购）
     *
     * 步骤：
     *   1. 校验分类存在且启用中
     *   2. 组装 Listing 实体（userId 从上层传入，绝不从 DTO 里读，防止越权）
     *   3. 状态置为 1（正常），createTime/updateTime 由 MetaObjectHandler 自动填
     *   4. 入库
     *
     * @param req    请求 DTO（Controller 层已经用 @Valid 触发过字段校验）
     * @param userId 当前登录用户 ID（从 Session 里拿，不接受客户端传参）
     * @return 创建成功的 Listing（含数据库回填的 id、时间戳）
     * @throws IllegalArgumentException 分类不存在时抛出，被 GlobalExceptionHandler 转成 400
     */
    // rollbackFor = Exception.class：受检异常也回滚（Spring 默认只对 RuntimeException 回滚）
    @Transactional(rollbackFor = Exception.class)
    public Listing createListing(ListingRequest req, Long userId)
    {
        // 1. 分类校验：防止前端传一个已被禁用或压根不存在的 categoryId
        Category category = categoryMapper.selectById(req.getCategoryId());
        if (category == null || category.getStatus() == null || category.getStatus() != 1)
        {
            throw new IllegalArgumentException("分类不存在或已停用");
        }

        // 2. 组装实体
        Listing listing = new Listing();
        listing.setType(req.getType());
        listing.setCategoryId(req.getCategoryId());
        listing.setTitle(req.getTitle().trim());
        listing.setDescription(req.getDescription().trim());
        listing.setPrice(req.getPrice());     // 允许 null（面议）
        listing.setImages(req.getImages());
        listing.setContact(req.getContact().trim());
        listing.setServerName(req.getServerName());
        listing.setAccountLevel(req.getAccountLevel());
        listing.setCharacterName(req.getCharacterName());

        // 3. 服务端强制字段（绝不采信客户端）
        listing.setUserId(userId);
        listing.setStatus(1);
        // createTime / updateTime 由 MyBatisPlusConfig 的 MetaObjectHandler 自动填

        // 4. 入库；insert 后 listing.id 会被自动回填
        listingMapper.insert(listing);
        return listing;
    }

    /**
     * 为某条 Listing 上传图片
     *
     * 业务规则：
     *   1. Listing 必须存在且状态为 1（正常）
     *   2. 只有 Listing 的作者（userId 匹配）才能上传，否则视为越权
     *   3. 单条 Listing 累计最多 {@value #MAX_IMAGES_PER_LISTING} 张图，超过则拒绝
     *   4. 每张图片依次调 FileStorageService.store() 落盘并拿到 URL
     *   5. 新增 URL 追加到 listing.images（逗号分隔），入库
     *
     * @param listingId  目标 Listing 的 ID（URL 路径参数）
     * @param userId     当前登录用户 ID（从 Session 里拿，不接受客户端传参）
     * @param files      待上传的图片文件数组
     * @return 更新后的完整图片 URL 列表（含之前已有的和本次新上传的）
     * @throws IllegalArgumentException Listing 不存在 / 越权 / 数量超限 时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public List<String> attachImages(Long listingId, Long userId, MultipartFile[] files)
    {
        // 1. Listing 存在性校验
        Listing listing = listingMapper.selectById(listingId);
        if (listing == null || listing.getStatus() == null || listing.getStatus() != 1)
        {
            throw new IllegalArgumentException("信息不存在或已被删除");
        }

        // 2. 权限校验：只允许作者本人上传
        // 这里的越权防护极其重要——URL 里的 listingId 是用户可篡改的
        if (!userId.equals(listing.getUserId()))
        {
            throw new IllegalArgumentException("无权修改他人发布的信息");
        }

        // 3. 空数组校验
        if (files == null || files.length == 0)
        {
            throw new IllegalArgumentException("请至少选择一张图片");
        }

        // 4. 数量校验：现有 + 新增 ≤ 上限
        List<String> existing = parseImages(listing.getImages());
        if (existing.size() + files.length > MAX_IMAGES_PER_LISTING)
        {
            throw new IllegalArgumentException(
                    "图片总数不能超过 " + MAX_IMAGES_PER_LISTING + " 张（当前已有 " + existing.size() + " 张）");
        }

        // 5. 逐个保存
        // 若中间某张失败会抛异常，@Transactional 会回滚数据库更新；
        // 但已经落盘的前几张图会残留（磁盘不受事务管理）——v1 阶段可接受，
        // 后续可加"补偿删除"逻辑或改用对象存储的事务性 API
        List<String> newUrls = new ArrayList<>(files.length);
        for (MultipartFile file : files)
        {
            newUrls.add(fileStorageService.store(file));
        }

        // 6. 拼接并更新 listing.images
        List<String> allUrls = new ArrayList<>(existing);
        allUrls.addAll(newUrls);
        // 用 LambdaUpdateWrapper 只写目标列，不能用 updateById(entity)：
        //   updateById 会把实体里所有非 null 字段原样写回，其中就包括 view_count ——
        //   而 listing 是几分钟前读出来的，这期间有人浏览过，
        //   浏览量会被这个陈旧值覆盖回去（计数悄悄倒退）。
        listingMapper.update(null, new LambdaUpdateWrapper<Listing>()
                .eq(Listing::getId, listingId)
                .set(Listing::getImages, String.join(",", allUrls))
                .set(Listing::getUpdateTime, LocalDateTime.now()));

        return allUrls;
    }

    /**
     * 把逗号分隔的图片字符串解析为列表
     * null 或空串返回空 List，绝不返回 null（避免调用方 NPE）
     */
    private List<String> parseImages(String images)
    {
        if (!StringUtils.hasText(images))
        {
            return new ArrayList<>();
        }
        // 按逗号切分，过滤空白项
        return new ArrayList<>(Arrays.stream(images.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toList());
    }

    /**
     * 编辑自己发布的信息
     *
     * 业务规则：
     *   1. 信息必须存在，且状态为 1（正常）。已删除(0)和已被管理员隐藏(2)的不可编辑 ——
     *      隐藏中的内容应该由管理员先恢复，否则作者改了也看不到，只会更困惑
     *   2. 必须是作者本人（防 IDOR 越权）
     *   3. 分类必须存在且启用中（和创建时同一套校验）
     *   4. 不允许通过这个接口改 status / userId / createTime —— 这些字段不在 DTO 里，
     *      即使客户端构造了也传不进来
     *
     * 为什么用 UpdateWrapper 而不是 updateById(entity)：
     *   MyBatis-Plus 默认的字段策略是 NOT_NULL，updateById 会**跳过值为 null 的字段**。
     *   这一点对"编辑"是致命的：
     *     用户把"角色名"清空 → 实体里是 null → SQL 里根本没有这一列 → 旧值留在库里。
     *     用户看到保存成功了，回头一看内容没变，只能怀疑系统坏了。
     *   UpdateWrapper 的 set() 是无条件的，null 会老老实实写成 SQL NULL。
     *   代价是 updateTime 要自己填（MetaObjectHandler 只在按实体更新时触发）。
     *
     * @param id     待编辑信息的 ID
     * @param userId 当前登录用户 ID（从 Session 拿，不接受客户端传参）
     * @param req    请求 DTO（Controller 层已用 @Valid 校验过）
     * @return 更新后的最新实体（重新查库，保证 createTime / status / updateTime 都是库里的真值）
     * @throws IllegalArgumentException 信息不存在 / 状态不允许 / 分类无效时抛出（400）
     * @throws SecurityException        非本人操作时抛出（403）
     */
    @Transactional(rollbackFor = Exception.class)
    public Listing updateMyListing(Long id, Long userId, ListingRequest req)
    {
        // 1. 存在性与状态校验
        Listing listing = listingMapper.selectById(id);
        if (listing == null)
        {
            throw new IllegalArgumentException("信息不存在");
        }
        if (listing.getStatus() == null || listing.getStatus() != 1)
        {
            throw new IllegalArgumentException("已删除、已隐藏或已售出的信息不能编辑");
        }

        // 2. 权限校验：只有作者本人能改
        //    URL 里的 id 是用户可以随意改的，这一层不能省
        if (!userId.equals(listing.getUserId()))
        {
            throw new SecurityException("无权修改他人发布的信息");
        }

        // 3. 分类校验：前端可以传一个已被停用的 categoryId
        Category category = categoryMapper.selectById(req.getCategoryId());
        if (category == null || category.getStatus() == null || category.getStatus() != 1)
        {
            throw new IllegalArgumentException("分类不存在或已停用");
        }

        // 4. 逐字段显式赋值（null 也要写进去，见方法注释）
        LambdaUpdateWrapper<Listing> update = new LambdaUpdateWrapper<>();
        update.eq(Listing::getId, id)
                .set(Listing::getType, req.getType())
                .set(Listing::getCategoryId, req.getCategoryId())
                .set(Listing::getTitle, req.getTitle().trim())
                .set(Listing::getDescription, req.getDescription().trim())
                // price 允许 null（面议）
                .set(Listing::getPrice, req.getPrice())
                .set(Listing::getContact, req.getContact().trim())
                // 账号三件套允许 null：从账号类分类改成普通分类时，这三个字段必须真正清空
                .set(Listing::getServerName, req.getServerName())
                .set(Listing::getAccountLevel, req.getAccountLevel())
                .set(Listing::getCharacterName, req.getCharacterName())
                // images 语义特殊：null = "不动原有图片"，非 null = 整体替换
                // （编辑页会先 PUT 保留的那几张，再单独调用上传接口追加新图）
                .set(req.getImages() != null, Listing::getImages, req.getImages())
                .set(Listing::getUpdateTime, LocalDateTime.now());

        listingMapper.update(null, update);

        // 5. 重新查一次再返回：status/createTime 这些没改的字段也以库为准
        return listingMapper.selectById(id);
    }

    /**
     * 分页查询"我发布的信息"
     *
     * 与公开浏览的 pageListings 区别：
     *   - 只按 userId 过滤，不看类型/分类/关键词（我的信息通常不多，不需要再筛）
     *   - 包含状态 1（正常）、2（已隐藏）和 3（已售出），但排除状态 0（已删除）
     *     → 让用户在"我的信息"里也能看到被自己隐藏或已售出的内容，可以恢复或彻底删除
     *   - 不限制 status=1，因为发布者自己看自己被隐藏的内容是合理的
     *
     * @param userId 当前登录用户 ID（Controller 从 Session 取，不接受客户端传参）
     * @param page   页码（从 1 开始）
     * @param size   每页条数
     */
    public Page<ListingSummaryVO> getMyListings(Long userId, int page, int size)
    {
        Page<Listing> pageParam = new Page<>(page, size);

        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        // 只查自己发布的
        wrapper.eq("user_id", userId);
        // 排除已彻底删除的记录（status = 0）
        // .ne：not equal，SQL 里的 <>
        wrapper.ne("status", 0);
        // 按发布时间倒序
        wrapper.orderByDesc("create_time");

        Page<Listing> entityPage = listingMapper.selectPage(pageParam, wrapper);
        // 本人查看自己的信息，联系方式照常返回。
        // userId 就是当前登录用户本人，所以直接用它来判断"我收藏了哪些"
        return fillSummaries(entityPage, true, userId);
    }

    /**
     * 分页查询某个用户公开发布的信息（用户主页用）
     *
     * 与 getMyListings 的区别：
     *   - 只返回 status=1（公开列表里看得到的那些），不包含已隐藏/已删除/已售出
     *   - 不返回联系方式（主页是公开页面，联系方式仍只在详情页里按条展示）
     *
     * @param userId 目标用户 ID
     * @param page   页码
     * @param size   每页条数
     */
    public Page<ListingSummaryVO> getUserPublicListings(Long userId, int page, int size)
    {
        return getUserPublicListings(userId, null, page, size);
    }

    /**
     * 分页查询某个用户公开发布的信息（带当前用户视角）
     *
     * @param userId        目标用户 ID
     * @param currentUserId 当前登录用户 ID，null 表示未登录
     * @param page          页码
     * @param size          每页条数
     */
    public Page<ListingSummaryVO> getUserPublicListings(Long userId, Long currentUserId, int page, int size)
    {
        Page<Listing> pageParam = new Page<>(page, size);

        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        // 主页是公开页面，口径必须和首页一致：只有正常状态的信息
        wrapper.eq("status", 1);
        wrapper.orderByDesc("create_time").orderByDesc("id");

        Page<Listing> entityPage = listingMapper.selectPage(pageParam, wrapper);
        // 公开页面，不带联系方式
        return fillSummaries(entityPage, false, currentUserId);
    }

    /**
     * 统计某个用户公开可见的信息数量
     */
    public long countUserPublicListings(Long userId)
    {
        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        wrapper.eq("status", 1);
        return listingMapper.selectCount(wrapper);
    }

    /**
     * 删除自己的信息（软删除：将 status 置为 0，行仍在库里保留审计痕迹）
     *
     * 业务规则：
     *   1. Listing 必须存在（selectById 拿到非 null）
     *   2. 已经是 status=0 的视为"已删除"，重复删除不算错但也不做事（幂等）
     *   3. **必须是作者本人**才能删除 —— 防 IDOR 越权
     *
     * 为什么用软删除而不是物理 delete：
     *   - 保留证据：一旦发生纠纷、举报处理，管理员仍能追溯这条内容
     *   - 可撤销：v1 未提供，但 status 从 0 改回 1 就是"恢复"
     *   - 引用完整性：如果将来引入订单/评论等外键，物理删会破坏关联
     *
     * @param id     待删除信息的 ID
     * @param userId 当前登录用户 ID
     * @throws IllegalArgumentException 信息不存在时抛出
     * @throws SecurityException        非本人操作时抛出（Controller 层可映射为 403）
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteMyListing(Long id, Long userId)
    {
        Listing listing = listingMapper.selectById(id);
        if (listing == null)
        {
            throw new IllegalArgumentException("信息不存在");
        }

        // 幂等：已删除的重复调用直接返回，不视为错误
        if (listing.getStatus() != null && listing.getStatus() == 0)
        {
            return;
        }

        // 权限校验：与 attachImages 里的用法一致
        // 用 SecurityException 而不是 IllegalArgumentException 是有意的：
        // 前者语义是"权限问题"，Controller 可以映射为 HTTP 403；
        // 后者是"输入错误"，映射为 HTTP 400。区分开来利于前端针对性提示。
        if (!userId.equals(listing.getUserId()))
        {
            throw new SecurityException("无权删除他人发布的信息");
        }

        // 软删除：只改 status，行本身保留。
        // 用 LambdaUpdateWrapper 只写目标列 —— updateById(entity) 会把实体里
        // 所有非 null 字段原样写回，其中包括几分钟前读到的 view_count，
        // 会把期间产生的浏览量覆盖回陈旧值。
        listingMapper.update(null, new LambdaUpdateWrapper<Listing>()
                .eq(Listing::getId, id)
                .set(Listing::getStatus, 0)
                .set(Listing::getUpdateTime, LocalDateTime.now()));
    }

    // ================== 已售出 / 重新上架 ==================

    /**
     * 把信息标记为已售出（status = 3）
     *
     * 业务规则：
     *   1. 只有作者本人能操作（防 IDOR 越权）
     *   2. 已删除(0)、已隐藏(2)的信息不能标记 —— 它们本来就不在公开列表里，
     *      先让它们回到正常状态才有意义；已隐藏的内容还需要管理员先恢复
     *   3. 已经是已售出(3)时直接返回，保持幂等（重复点击不报错、不刷新售出时间）
     *
     * 为什么用 UpdateWrapper 而不是 updateById(entity)：
     *   updateById 会把读出来的 view_count 一起写回，覆盖这期间产生的浏览量。
     *   与 attachImages / deleteMyListing 的处理保持一致，只写目标列。
     *
     * @param id     信息 ID
     * @param userId 当前登录用户 ID（Controller 从 Session 换算，不接受客户端传参）
     * @return 更新后的最新实体
     * @throws IllegalArgumentException 信息不存在 / 状态不允许时抛出（400）
     * @throws SecurityException        非作者操作时抛出（403）
     */
    @Transactional(rollbackFor = Exception.class)
    public Listing markSold(Long id, Long userId)
    {
        Listing listing = listingMapper.selectById(id);
        if (listing == null)
        {
            throw new IllegalArgumentException("信息不存在");
        }
        if (!userId.equals(listing.getUserId()))
        {
            throw new SecurityException("无权操作他人发布的信息");
        }
        if (listing.getStatus() != null && listing.getStatus() == 0)
        {
            throw new IllegalArgumentException("已删除的信息不能标记为已售出");
        }
        if (listing.getStatus() != null && listing.getStatus() == 2)
        {
            throw new IllegalArgumentException("已隐藏的信息不能标记为已售出，请先联系管理员恢复");
        }
        // 幂等：已经是已售出就不用再写一次，避免刷新 sold_time
        if (listing.getStatus() != null && listing.getStatus() == STATUS_SOLD)
        {
            return listing;
        }

        listingMapper.update(null, new LambdaUpdateWrapper<Listing>()
                .eq(Listing::getId, id)
                .set(Listing::getStatus, STATUS_SOLD)
                .set(Listing::getSoldTime, LocalDateTime.now())
                .set(Listing::getUpdateTime, LocalDateTime.now()));

        return listingMapper.selectById(id);
    }

    /**
     * 把已售出的信息重新上架（status 从 3 回到 1）
     *
     * 业务规则与 {@link #markSold} 对称：
     *   - 只有作者本人能操作
     *   - 已删除 / 已隐藏的信息不能通过这个入口恢复（它们不是"售出"造成的）
     *   - 本来就在售（status = 1）时直接返回，保持幂等
     *   - 重新上架会清空 sold_time
     *
     * @param id     信息 ID
     * @param userId 当前登录用户 ID
     * @return 更新后的最新实体
     * @throws IllegalArgumentException 信息不存在 / 状态不允许时抛出
     * @throws SecurityException        非作者操作时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public Listing unmarkSold(Long id, Long userId)
    {
        Listing listing = listingMapper.selectById(id);
        if (listing == null)
        {
            throw new IllegalArgumentException("信息不存在");
        }
        if (!userId.equals(listing.getUserId()))
        {
            throw new SecurityException("无权操作他人发布的信息");
        }
        if (listing.getStatus() != null && listing.getStatus() == 0)
        {
            throw new IllegalArgumentException("已删除的信息不能重新上架");
        }
        if (listing.getStatus() != null && listing.getStatus() == 2)
        {
            throw new IllegalArgumentException("已隐藏的信息不能重新上架，请先联系管理员恢复");
        }
        // 幂等：本来就在售，不需要再写一次
        if (listing.getStatus() == null || listing.getStatus() != STATUS_SOLD)
        {
            return listing;
        }

        listingMapper.update(null, new LambdaUpdateWrapper<Listing>()
                .eq(Listing::getId, id)
                .set(Listing::getStatus, 1)
                // set(column, null) 是无条件的，会把 sold_time 真正写成 NULL
                .set(Listing::getSoldTime, null)
                .set(Listing::getUpdateTime, LocalDateTime.now()));

        return listingMapper.selectById(id);
    }

    // ================== 管理员方法 ==================
    // 以下方法仅供管理后台使用，不做所有权校验。
    // 调用者是否为管理员由 SecurityConfig 的 URL 规则 + AdminController 兜底保证：
    //   .requestMatchers("/api/admin/**").hasRole("ADMIN")
    // Service 层保持"接到就干"的语义，避免与安全层重复防守导致规则漂移。

    /**
     * 管理员：分页查询所有信息（任意状态）
     *
     * 与公开的 pageListings 关键差异：
     *   - 不强制 status=1；status 由参数决定（null=不过滤，能看到已删除/已隐藏/已售出的）
     *   - 支持按 userId 反查某个用户发布的所有内容，方便管理员追溯问题账号
     *
     * @param type       类型筛选（1-售卖, 2-求购），null 不筛
     * @param categoryId 分类筛选，null 不筛
     * @param status     状态筛选（0-已删除, 1-正常, 2-已隐藏, 3-已售出），null 不筛
     * @param userId     发布者筛选，null 不筛
     * @param keyword    标题/描述模糊搜索，null 或空串不筛
     */
    public Page<ListingSummaryVO> getAllListings(Integer type, Long categoryId, Integer status,
                                                 Long userId, String keyword, int page, int size)
    {
        return getAllListings(type, categoryId, status, userId, keyword, null, null, page, size);
    }

    /**
     * 管理员：分页查询所有信息（带当前用户视角与排序方式）
     *
     * @param type          类型筛选（1-售卖, 2-求购），null 不筛
     * @param categoryId    分类筛选，null 不筛
     * @param status        状态筛选（0-已删除, 1-正常, 2-已隐藏, 3-已售出），null 不筛
     * @param userId        发布者筛选，null 不筛
     * @param keyword       标题/描述模糊搜索，null 或空串不筛
     * @param currentUserId 当前登录用户 ID，null 表示未登录
     * @param sort          排序方式（latest / hot），null 表示默认按时间倒序
     */
    public Page<ListingSummaryVO> getAllListings(Integer type, Long categoryId, Integer status,
                                                 Long userId, String keyword,
                                                 Long currentUserId, String sort, int page, int size)
    {
        Page<Listing> pageParam = new Page<>(page, size);

        QueryWrapper<Listing> wrapper = new QueryWrapper<>();
        if (type != null)
        {
            wrapper.eq("type", type);
        }
        if (categoryId != null)
        {
            wrapper.eq("category_id", categoryId);
        }
        if (status != null)
        {
            wrapper.eq("status", status);
        }
        if (userId != null)
        {
            wrapper.eq("user_id", userId);
        }
        if (StringUtils.hasText(keyword))
        {
            wrapper.and(w -> w.like("title", keyword).or().like("description", keyword));
        }
        applySort(wrapper, ListingSort.from(sort));

        Page<Listing> entityPage = listingMapper.selectPage(pageParam, wrapper);
        // 管理员有权查看联系方式
        return fillSummaries(entityPage, true, currentUserId);
    }

    /**
     * 管理员：隐藏信息（status = 2）
     *
     * 与 deleteMyListing 的软删除（status=0）的语义差异：
     *   - 隐藏：内容有争议但不确定要不要删，先从公开列表撤下，作者本人在"我的信息"里仍能看到并可申诉
     *   - 删除：违规坐实，从"我的信息"里也撤下（发布者可能只以为管理员拒绝加精，实际是已删除）
     *
     * 幂等：已经是 2 的重复调用不视为错误
     *
     * @throws IllegalArgumentException 信息不存在时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public void hideListing(Long id)
    {
        Listing listing = listingMapper.selectById(id);
        if (listing == null)
        {
            throw new IllegalArgumentException("信息不存在");
        }
        // 幂等：已隐藏直接返回
        if (listing.getStatus() != null && listing.getStatus() == 2)
        {
            return;
        }
        // 只写目标列：updateById(entity) 会把读出来时的 view_count 一起写回去，
        // 把这段时间里产生的浏览量覆盖掉
        listingMapper.update(null, new LambdaUpdateWrapper<Listing>()
                .eq(Listing::getId, id)
                .set(Listing::getStatus, 2)
                .set(Listing::getUpdateTime, LocalDateTime.now()));
    }

    /**
     * 管理员：物理删除信息（从数据库彻底清除，不可恢复）
     *
     * 与 deleteMyListing 的软删除区别：
     *   - 软删除：把 status 改为 0，行仍在，可审计、可恢复
     *   - 物理删除：DELETE FROM listing WHERE id = ?，行消失
     *
     * 使用场景：
     *   - 明显的 SPAM、色情、诈骗等内容，无审计价值
     *   - 用户申请注销账号并要求清空数据
     *
     * ⚠️ 谨慎使用：一旦执行无法回滚（事务提交后）。前端应二次确认。
     *
     * @throws IllegalArgumentException 信息不存在时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public void physicalDelete(Long id)
    {
        // deleteById 前先查一次：区分"不存在"和"删除失败"两种情况
        // 直接调用 deleteById 也能删，但返回受影响行数为 0，
        // 上层只知道"没删成"，不知道是原本就没有还是并发情况下被别人先删了
        Listing listing = listingMapper.selectById(id);
        if (listing == null)
        {
            throw new IllegalArgumentException("信息不存在");
        }
        // 先清收藏记录：listing 一旦物理删除，收藏行就成了指向空气的孤儿。
        // 数据库里有 FK ON DELETE CASCADE 兜底，但这里显式删一遍 ——
        //   1. 测试库(H2)没有外键，两边行为必须一致
        //   2. 不依赖 DBA 记得建约束
        listingFavoriteMapper.deleteByListingId(id);
        listingMapper.deleteById(id);
    }

    // ================== 浏览量与收藏 ==================

    /**
     * 记录一次浏览
     *
     * 口径：每次打开详情页 +1。不做 session 去重、不排除作者、刷新页面再计一次。
     *
     * 为什么不挂在 GET /api/listings/{id} 上：
     *   - 编辑页加载表单也要 GET 详情，作者每次编辑都会给自己刷一次浏览量
     *   - 详情页有"重新加载"按钮，失败重试会重复计数
     *   - GET 带副作用就不再幂等，代理缓存和爬虫预取都会放大计数
     * 所以计数独立成一个 POST 接口，由前端在页面挂载后调一次。
     *
     * @param listingId 信息 ID
     * @return 自增后的浏览量
     * @throws IllegalArgumentException 信息不存在或已下架时抛出（400）
     */
    @Transactional(rollbackFor = Exception.class)
    public int recordView(Long listingId)
    {
        // 原子自增：一条 UPDATE，InnoDB 的行锁保证并发下不丢计数
        int affected = listingMapper.incrementViewCount(listingId);
        if (affected == 0)
        {
            throw new IllegalArgumentException("信息不存在或已下架");
        }
        // 再读一次拿当前值。
        // 为什么不在 UPDATE 里顺手返回：MySQL 的 LAST_INSERT_ID(view_count + 1) 技巧
        // 在 H2 上不可用（测试库会直接报 SQL 语法错），而 UPDATE 的受影响行数只有 0/1。
        //
        // 并发语义：这里读到的是"此刻的最新值"，可能比本次请求自己贡献的那 1 更大
        //（别人刚好也访问了同一条），但绝不会更小 —— 没有减法，展示上不会"计数倒退"。
        Listing latest = listingMapper.selectById(listingId);
        return latest == null || latest.getViewCount() == null ? 0 : latest.getViewCount();
    }

    /**
     * 收藏一条信息（幂等）
     *
     * @param listingId 信息 ID
     * @param userId    当前登录用户 ID
     * @return true = 本次新增的收藏；false = 之前就已经收藏过
     * @throws IllegalArgumentException 信息不存在或已下架时抛出（400）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean addFavorite(Long listingId, Long userId)
    {
        // 1. 信息必须存在且可见（已删除/已隐藏的不能收藏）
        Listing listing = listingMapper.selectById(listingId);
        if (listing == null || listing.getStatus() == null || listing.getStatus() != 1)
        {
            throw new IllegalArgumentException("信息不存在或已下架");
        }

        // 2. 快路径：已经收藏过就直接返回 false，不发 INSERT
        //    （绝大多数重复点击都走这里）
        if (listingFavoriteMapper.selectCount(
                new QueryWrapper<ListingFavorite>()
                        .eq("user_id", userId)
                        .eq("listing_id", listingId)) > 0)
        {
            return false;
        }

        // 3. 慢路径：尝试插入
        ListingFavorite favorite = new ListingFavorite();
        favorite.setUserId(userId);
        favorite.setListingId(listingId);
        // createTime 交给 DB 的 DEFAULT CURRENT_TIMESTAMP
        //（MyBatis-Plus 的 NOT_NULL 插入策略会跳过 null 字段，正好落到默认值上）
        try
        {
            listingFavoriteMapper.insert(favorite);
            return true;
        }
        catch (DuplicateKeyException e)
        {
            // 4. 并发下的兜底：另一个请求刚好先插进去了。
            //    唯一键 uk_fav_user_listing 挡住了重复行，把它当成"已收藏"返回即可。
            //
            //    ⚠️ 这个异常必须被 catch 住 —— 漏出去会被 GlobalExceptionHandler 的
            //    兜底分支转成 500 "系统繁忙"，用户看到的是莫名其妙的服务错误。
            //    （Spring 只对**逃出方法**的异常标记事务回滚，catch 住后继续执行是安全的）
            return false;
        }
    }

    /**
     * 取消收藏（幂等）
     *
     * @param listingId 信息 ID
     * @param userId    当前登录用户 ID
     * @return true = 本次真的删掉了；false = 本来就没收藏
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean removeFavorite(Long listingId, Long userId)
    {
        int deleted = listingFavoriteMapper.delete(
                new QueryWrapper<ListingFavorite>()
                        .eq("user_id", userId)
                        .eq("listing_id", listingId));
        return deleted > 0;
    }

    /**
     * 分页查询"我的收藏"
     *
     * 只返回还能看到的信息：被软删除(0)或被管理员隐藏(2)的信息不在列表里，
     * 已售出(3)的信息保留（前端会标上"已售出"），收藏记录本身也保留。
     *
     * 总数与数据查询用**完全相同**的 WHERE 条件 —— 见
     * {@link com.xiaoyao.mapper.ListingFavoriteMapper#countVisibleFavorites} 的说明。
     *
     * @param userId 当前登录用户 ID
     * @param page   页码（从 1 开始）
     * @param size   每页条数
     */
    public Page<ListingSummaryVO> getMyFavorites(Long userId, int page, int size)
    {
        Page<ListingSummaryVO> voPage = new Page<>(page, size);
        long total = listingFavoriteMapper.countVisibleFavorites(userId);
        voPage.setTotal(total);
        if (total == 0)
        {
            voPage.setRecords(new ArrayList<>());
            return voPage;
        }

        // offset 用 long 算：页码很大时 (page-1)*size 会溢出 int
        int current = Math.max(1, page);
        long offset = (long) (current - 1) * size;
        List<Listing> listings =
                listingFavoriteMapper.selectVisibleFavoritedListings(userId, offset, size);

        // 不带联系方式：这些是别人的信息，联系方式仍然只在详情页按条展示
        voPage.setRecords(toSummaries(listings, false, userId));
        return voPage;
    }
}
