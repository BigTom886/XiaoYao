package com.xiaoyao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xiaoyao.dto.FavoriteCountDTO;
import com.xiaoyao.entity.Listing;
import com.xiaoyao.entity.ListingFavorite;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 收藏关系 Mapper
 *
 * 全部用注解绑定 SQL，不写 XML —— 本项目一个 XML Mapper 都没有，
 * 单条语句用注解更直观；只有需要动态 SQL 时才值得开 XML。
 *
 * 性能约束（与 ListingService.toSummaries 的批量加载铁律一致）：
 *   统计收藏数必须一次 GROUP BY 拿回整页，绝不能逐条查。
 */
// @Mapper：MyBatis 注解，标识这是一个数据访问接口，Spring 启动时自动生成代理实现
@Mapper
public interface ListingFavoriteMapper extends BaseMapper<ListingFavorite>
{

    /**
     * 批量统计一批信息各自被收藏了多少次
     *
     * 一次 GROUP BY 把整页的收藏数捞回来 —— 这是"批量加载"原则的延续：
     * 朴素写法是遍历每条信息 selectCount 一次，一页 12 条就是 12 条 SQL（N+1）。
     *
     * 别名列用下划线风格（listing_id / favorite_count）：
     *   MySQL 会原样返回别名；H2 会把别名转成大写。
     *   两种情况下 MyBatis 的 map-underscore-to-camel-case 都能正确映射到
     *   listingId / favoriteCount —— 用驼峰别名反而会在 H2 上对不上。
     *
     * @param listingIds 信息 ID 集合（调用方保证非空，空集合会生成非法的 IN ()）
     * @return 每个被收藏过的信息一行
     */
    @Select({
            "<script>",
            "SELECT listing_id, COUNT(*) AS favorite_count",
            "FROM listing_favorite",
            "WHERE listing_id IN",
            "<foreach collection='listingIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "GROUP BY listing_id",
            "</script>"
    })
    List<FavoriteCountDTO> countByListingIds(@Param("listingIds") Collection<Long> listingIds);

    /**
     * 批量查"当前用户收藏了其中哪些信息"
     *
     * 同样是一次 IN 查询，绝不逐条问"这条我收藏了吗"。
     *
     * @param userId     当前用户 ID
     * @param listingIds 信息 ID 集合（调用方保证非空）
     * @return 被该用户收藏的信息 ID 列表
     */
    @Select({
            "<script>",
            "SELECT listing_id",
            "FROM listing_favorite",
            "WHERE user_id = #{userId} AND listing_id IN",
            "<foreach collection='listingIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "</script>"
    })
    List<Long> selectFavoritedListingIds(@Param("userId") Long userId,
                                          @Param("listingIds") Collection<Long> listingIds);

    /**
     * 物理删除信息时清掉它的收藏记录
     *
     * 生产库里这条数据会被外键的 ON DELETE CASCADE 自动清掉，
     * 但测试库（H2）没有外键，两边行为必须一致 ——
     * 所以 Service 层显式调一次，不依赖数据库兜底。
     *
     * @param listingId 被删除的信息 ID
     * @return 删除的行数
     */
    @Delete("DELETE FROM listing_favorite WHERE listing_id = #{listingId}")
    int deleteByListingId(@Param("listingId") Long listingId);

    /**
     * 统计"我的收藏"里还能看到的条数
     *
     * 必须和 {@link #selectVisibleFavoritedListings} 用完全相同的 WHERE 条件 ——
     * 两边口径不一致的话，总数和实际能翻出来的条数就对不上，
     * 翻到最后一页会看到空白。
     *
     * @param userId 当前用户 ID
     * @return 收藏且信息仍处于正常状态（status=1）或已售出（status=3）的条数
     *
     * 已售出的信息仍然保留在收藏夹里：用户收藏它时它还在售，
     * 直接让它消失会让"我的收藏"看起来少了东西；展示时由前端标上"已售出"即可。
     */
    @Select("SELECT COUNT(*) FROM listing_favorite f "
            + "INNER JOIN listing l ON l.id = f.listing_id "
            + "WHERE f.user_id = #{userId} AND l.status IN (1, 3)")
    long countVisibleFavorites(@Param("userId") Long userId);

    /**
     * 分页查询"我的收藏"里还能看到的信息
     *
     * ⚠️ 必须先 JOIN listing 过滤掉不可见的，再分页：
     *   如果先分页收藏表（拿 12 个 id）再回表查 listing，
     *   前 12 条收藏里有几条指向已删除的信息时，回表只剩 9 条，
     *   而 total 仍然是收藏总数 —— 翻页会错位、会漏数据。
     *
     * 排序按**收藏时间**倒序（"我最近收藏的"在前），不是按信息发布时间。
     *
     * @param userId 当前用户 ID
     * @param offset  偏移量
     * @param limit   取多少条
     * @return 当前页的信息实体
     */
    @Select("SELECT l.* FROM listing_favorite f "
            + "INNER JOIN listing l ON l.id = f.listing_id "
            + "WHERE f.user_id = #{userId} AND l.status IN (1, 3) "
            + "ORDER BY f.create_time DESC, f.id DESC "
            + "LIMIT #{limit} OFFSET #{offset}")
    List<Listing> selectVisibleFavoritedListings(@Param("userId") Long userId,
                                                 @Param("offset") long offset,
                                                 @Param("limit") long limit);
}
