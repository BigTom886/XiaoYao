package com.xiaoyao.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.xiaoyao.entity.Category;
import com.xiaoyao.mapper.CategoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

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
}
