package com.xiaoyao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xiaoyao.entity.Category;
import org.apache.ibatis.annotations.Mapper;

// @Mapper：MyBatis 注解，标识这是一个数据访问接口，Spring 启动时自动生成代理实现
// 继承 BaseMapper<Category> 后自动获得对 category 表的基础 CRUD 方法
@Mapper
public interface CategoryMapper extends BaseMapper<Category>
{
}
