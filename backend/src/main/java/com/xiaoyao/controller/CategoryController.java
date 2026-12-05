package com.xiaoyao.controller;

import com.xiaoyao.entity.Category;
import com.xiaoyao.service.CategoryService;
import com.xiaoyao.vo.Result;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 分类接口
 *
 * 提供公开的分类列表查询，供前端首页显示筛选标签
 */
// @RestController：Spring 注解，等价于 @Controller + @ResponseBody
// 表示这是一个 REST 风格的控制器，所有方法返回值自动序列化成 JSON 响应给前端
@RestController
// @Tag：OpenAPI 文档里的分组名
@Tag(name = "分类", description = "信息分类查询（公开）")
// @RequestMapping：Spring 注解，指定该控制器所有接口的公共 URL 前缀
// 最终访问路径为 /api/categories
@RequestMapping("/api/categories")
// @RequiredArgsConstructor：Lombok 注解，为 final 字段生成构造函数用于依赖注入
@RequiredArgsConstructor
public class CategoryController
{

    private final CategoryService categoryService;

    /**
     * 获取所有正常状态的分类
     * 访问: GET /api/categories
     */
    // @GetMapping：Spring 注解，映射 HTTP GET 请求；不写路径表示直接匹配类上的 @RequestMapping
    @GetMapping
    public Result<List<Category>> list()
    {
        return Result.success(categoryService.listActive());
    }
}
