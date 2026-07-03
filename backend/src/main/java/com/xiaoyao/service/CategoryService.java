package com.xiaoyao.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xiaoyao.dto.CategoryRequest;
import com.xiaoyao.entity.Category;
import com.xiaoyao.mapper.CategoryMapper;
import com.xiaoyao.mapper.ListingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 分类业务服务
 *
 * Service 层的职责：处理业务逻辑，调用 Mapper 完成数据库操作，
 * 上层由 Controller 调用，下层依赖 Mapper。
 */
// @Service：Spring 注解，标识这是一个业务服务类，会被 Spring 容器管理，可被 Controller 注入
@Service
// @RequiredArgsConstructor：Lombok 注解，自动生成"所有 final 字段"的构造函数（用于依赖注入）
@RequiredArgsConstructor
public class CategoryService
{

    // final + @RequiredArgsConstructor 组合实现构造函数注入
    // Spring 会自动把 CategoryMapper 的实例传进来
    private final CategoryMapper categoryMapper;

    /**
     * 删除分类前需要检查是否还有 listing 引用它，
     * 所以要注入 ListingMapper 直接做一次 count 查询
     */
    private final ListingMapper listingMapper;

    /**
     * 查询所有正常状态的分类，按 sortOrder 升序排列
     */
    public List<Category> listActive()
    {
        // QueryWrapper：MyBatis-Plus 提供的条件构造器，用于动态拼接 WHERE / ORDER BY 等 SQL 片段
        QueryWrapper<Category> wrapper = new QueryWrapper<>();
        // 相当于 WHERE status = 1
        wrapper.eq("status", 1);
        // 相当于 ORDER BY sort_order ASC
        wrapper.orderByAsc("sort_order");
        return categoryMapper.selectList(wrapper);
    }

    // ================== 管理员方法 ==================
    // 与 ListingService 一致，Service 层不做管理员身份校验，
    // 由 SecurityConfig 的 /api/admin/** → hasRole("ADMIN") 保证

    /**
     * 管理员：查询所有分类（含禁用的），供后台管理页面展示
     */
    public List<Category> listAll()
    {
        QueryWrapper<Category> wrapper = new QueryWrapper<>();
        wrapper.orderByAsc("sort_order");
        return categoryMapper.selectList(wrapper);
    }

    /**
     * 管理员：新建分类
     *
     * 业务规则：
     *   1. 名称不能与已有分类重复（DB 有唯一约束，但提前校验能给用户更友好的提示）
     *   2. sortOrder 允许留空，默认为 0
     *   3. status 强制为 1（正常）—— 不允许创建时就禁用
     *
     * @throws IllegalArgumentException 名称重复时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public Category addCategory(CategoryRequest req)
    {
        String name = req.getName().trim();

        // 名称重复检查
        QueryWrapper<Category> wrapper = new QueryWrapper<>();
        wrapper.eq("name", name);
        // selectCount：MyBatis-Plus 提供的计数方法，返回 Long
        Long count = categoryMapper.selectCount(wrapper);
        if (count != null && count > 0)
        {
            throw new IllegalArgumentException("分类名称已存在");
        }

        Category category = new Category();
        category.setName(name);
        category.setIcon(StringUtils.hasText(req.getIcon()) ? req.getIcon().trim() : null);
        // 排序权重留空时给默认值 0
        category.setSortOrder(req.getSortOrder() != null ? req.getSortOrder() : 0);
        category.setStatus(1);
        // createTime / updateTime 由 MetaObjectHandler 自动填

        categoryMapper.insert(category);
        return category;
    }

    /**
     * 管理员：更新分类
     *
     * 业务规则：
     *   1. 分类必须存在
     *   2. 若名称有变，需再次检查唯一性（排除自己）
     *   3. status 字段不通过此接口修改（走独立的启用/禁用接口，v1 未实现）
     *
     * @throws IllegalArgumentException 分类不存在或名称重复时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public Category updateCategory(Long id, CategoryRequest req)
    {
        Category existing = categoryMapper.selectById(id);
        if (existing == null)
        {
            throw new IllegalArgumentException("分类不存在");
        }

        String newName = req.getName().trim();

        // 只有改了名字才需要重新检查唯一性
        if (!newName.equals(existing.getName()))
        {
            QueryWrapper<Category> wrapper = new QueryWrapper<>();
            wrapper.eq("name", newName);
            // .ne("id", id)：排除自己那一行，防止"改成自己名字"被误判为重复
            wrapper.ne("id", id);
            Long count = categoryMapper.selectCount(wrapper);
            if (count != null && count > 0)
            {
                throw new IllegalArgumentException("分类名称已存在");
            }
        }

        existing.setName(newName);
        existing.setIcon(StringUtils.hasText(req.getIcon()) ? req.getIcon().trim() : null);
        existing.setSortOrder(req.getSortOrder() != null ? req.getSortOrder() : existing.getSortOrder());
        // status 保持原值不变

        categoryMapper.updateById(existing);
        return existing;
    }

    /**
     * 管理员：删除分类
     *
     * 为什么用软删除（status=0）而不是物理 delete：
     *   - listing 表对 category_id 有外键约束 ON DELETE RESTRICT，
     *     只要还有 listing 引用该分类，物理删除就会因为 FK 违反而失败
     *   - 即便清理掉所有 listing，物理删除也会破坏历史订单/审计记录的可追溯性
     *   - 软删除后 listActive() 天然过滤掉禁用分类，公开界面不再展示它
     *
     * 前置校验：
     *   如果还有 status != 0（正常 or 已隐藏）的 listing 引用它，直接拒绝，
     *   引导管理员先处理这些内容再删分类。已删除（status=0）的 listing 不阻塞。
     *
     * 幂等：已经 status=0 的分类重复调用直接返回，不视为错误
     *
     * @throws IllegalArgumentException 分类不存在或有活跃 listing 引用时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id)
    {
        Category category = categoryMapper.selectById(id);
        if (category == null)
        {
            throw new IllegalArgumentException("分类不存在");
        }
        // 幂等：已禁用的重复调用直接返回
        if (category.getStatus() != null && category.getStatus() == 0)
        {
            return;
        }

        // 检查是否还有活跃 listing 引用此分类
        QueryWrapper<com.xiaoyao.entity.Listing> listingWrapper = new QueryWrapper<>();
        listingWrapper.eq("category_id", id);
        // ne("status", 0)：只关心还"活着"的 listing（正常 or 已隐藏）
        listingWrapper.ne("status", 0);
        Long activeCount = listingMapper.selectCount(listingWrapper);
        if (activeCount != null && activeCount > 0)
        {
            throw new IllegalArgumentException(
                    "该分类下还有 " + activeCount + " 条活跃信息，请先处理后再删除分类");
        }

        // 软删除：把 status 改为 0，公开列表不再显示
        category.setStatus(0);
        categoryMapper.updateById(category);
    }
}
