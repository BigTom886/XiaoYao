package com.xiaoyao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xiaoyao.entity.Listing;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

// @Mapper：MyBatis 注解，标识这是一个数据访问接口，Spring 启动时自动生成代理实现
// 继承 BaseMapper<Listing> 后自动获得对 listing 表的基础 CRUD 方法
@Mapper
public interface ListingMapper extends BaseMapper<Listing>
{

    /**
     * 浏览量原子自增
     *
     * 一条 UPDATE 搞定，绝不能"先查出来 +1 再写回去" ——
     * 后者在并发下会丢计数（两个请求都读到 5，各自写回 6）。
     * 交给数据库做自增，行锁保证不丢。
     *
     * 附带 status = 1：已删除(0) / 已隐藏(2) / 已售出(3)的信息不计数。
     * 受影响行数为 0 表示"信息不存在或不可见"，调用方据此返回 400。
     *
     * @param id 信息 ID
     * @return 受影响行数（0 或 1）
     */
    @Update("UPDATE listing SET view_count = view_count + 1 WHERE id = #{id} AND status = 1")
    int incrementViewCount(@Param("id") Long id);
}
