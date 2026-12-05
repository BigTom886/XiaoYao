package com.xiaoyao.dto;

import lombok.Data;

/**
 * 收藏统计投影对象
 *
 * 对应 "SELECT listing_id, COUNT(*) FROM listing_favorite WHERE listing_id IN (...) GROUP BY listing_id"
 * 的单行结果。它不是请求 DTO，而是一个**查询结果的承载对象** ——
 * 放在 dto 包里是因为它本质上是"传输用的数据形状"，不参与业务逻辑。
 */
@Data
public class FavoriteCountDTO
{

    /**
     * 被收藏的信息 ID
     */
    private Long listingId;

    /**
     * 该信息被收藏的总次数（所有人的收藏都算）
     */
    private Long favoriteCount;
}
