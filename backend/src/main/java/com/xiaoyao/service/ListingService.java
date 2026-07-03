package com.xiaoyao.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiaoyao.dto.ListingRequest;
import com.xiaoyao.entity.Category;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.mapper.CategoryMapper;
import com.xiaoyao.mapper.ListingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 信息（售卖/求购）业务服务
 *
 * 提供公开浏览接口：分页查询、按类型/分类筛选、关键词搜索、详情查询。
 * 关键词搜索使用 MySQL LIKE + idx_title 索引，未来可扩展为 Elasticsearch。
 */
// @Service：Spring 注解，标识这是一个业务服务类
@Service
// @RequiredArgsConstructor：Lombok 注解，为所有 final 字段生成构造函数，用于依赖注入
@RequiredArgsConstructor
public class ListingService
{

    private final ListingMapper listingMapper;

    /**
     * 校验分类是否存在 & 启用中
     * CategoryMapper 已经在 T012 建好
     */
    private final CategoryMapper categoryMapper;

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
     * 分页查询公开信息
     *
     * @param type       类型筛选（1-售卖, 2-求购），null 表示不筛选
     * @param categoryId 分类筛选，null 表示不筛选
     * @param keyword    关键词，模糊匹配标题和描述，为空表示不筛选
     * @param page       页码（从 1 开始）
     * @param size       每页条数
     */
    public Page<Listing> pageListings(Integer type, Long categoryId, String keyword, int page, int size)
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

        // 按发布时间倒序（最新的在前）
        wrapper.orderByDesc("create_time");

        // selectPage：MyBatis-Plus 分页查询方法，会自动加 LIMIT，并额外查一次总数
        return listingMapper.selectPage(pageParam, wrapper);
    }

    /**
     * 根据 ID 查询信息详情
     * 若信息不存在或状态非"正常"（已删除/已隐藏），返回 null
     */
    public Listing getById(Long id)
    {
        Listing listing = listingMapper.selectById(id);
        if (listing != null && listing.getStatus() != 1)
        {
            return null;
        }
        return listing;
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
        listing.setImages(String.join(",", allUrls));
        listingMapper.updateById(listing);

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
     * 分页查询"我发布的信息"
     *
     * 与公开浏览的 pageListings 区别：
     *   - 只按 userId 过滤，不看类型/分类/关键词（我的信息通常不多，不需要再筛）
     *   - 包含状态 1（正常）和 2（已隐藏），但排除状态 0（已删除）
     *     → 让用户在"我的信息"里也能看到被自己隐藏的内容，可以恢复或彻底删除
     *   - 不限制 status=1，因为发布者自己看自己被隐藏的内容是合理的
     *
     * @param userId 当前登录用户 ID（Controller 从 Session 取，不接受客户端传参）
     * @param page   页码（从 1 开始）
     * @param size   每页条数
     */
    public Page<Listing> getMyListings(Long userId, int page, int size)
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

        return listingMapper.selectPage(pageParam, wrapper);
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

        // 软删除：只改 status，行本身保留
        listing.setStatus(0);
        listingMapper.updateById(listing);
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
     *   - 不强制 status=1；status 由参数决定（null=不过滤，能看到已删除/已隐藏的）
     *   - 支持按 userId 反查某个用户发布的所有内容，方便管理员追溯问题账号
     *
     * @param type       类型筛选（1-售卖, 2-求购），null 不筛
     * @param categoryId 分类筛选，null 不筛
     * @param status     状态筛选（0-已删除, 1-正常, 2-已隐藏），null 不筛
     * @param userId     发布者筛选，null 不筛
     * @param keyword    标题/描述模糊搜索，null 或空串不筛
     */
    public Page<Listing> getAllListings(Integer type, Long categoryId, Integer status,
                                        Long userId, String keyword, int page, int size)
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
        wrapper.orderByDesc("create_time");

        return listingMapper.selectPage(pageParam, wrapper);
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
        listing.setStatus(2);
        listingMapper.updateById(listing);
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
        listingMapper.deleteById(id);
    }
}
