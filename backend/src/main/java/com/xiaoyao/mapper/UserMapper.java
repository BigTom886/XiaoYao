package com.xiaoyao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xiaoyao.entity.User;
import org.apache.ibatis.annotations.Mapper;

// @Mapper：MyBatis 注解，标识这是一个数据访问接口，Spring Boot 启动时会自动扫描并生成代理实现
// 继承 BaseMapper<User> 后，无需写 SQL 即可获得对 sys_user 表的基础增删改查方法（insert/deleteById/updateById/selectById/selectList 等）
@Mapper
public interface UserMapper extends BaseMapper<User>
{
}
