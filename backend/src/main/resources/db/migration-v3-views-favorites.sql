-- ============================================================================
-- 迁移脚本 v3：浏览量 + 收藏 + 热度排序
-- ----------------------------------------------------------------------------
-- 什么时候跑：
--   只有"用 v1/v2 版 schema.sql 建过库"的数据库需要跑一次。
--   新建库直接用最新的 db/schema.sql 即可，不用跑这个脚本。
--
-- 怎么跑：
--   mysql -u root -p xiaoyao < db/migration-v3-views-favorites.sql
--
-- 改了什么：
--   1. listing 表新增 view_count 列（浏览量）
--   2. listing 表新增两个索引（供"热度"排序走索引，避免 filesort）
--   3. 新建 listing_favorite 表（收藏关系）
--
-- 为什么：
--   1. view_count：给每条信息一个被打开过多少次。口径是"每次打开详情页 +1"，
--      不做 session 去重、不排除作者、刷新页面再计一次。
--      计数走独立的 POST /api/listings/{id}/view 接口，不塞进详情 GET ——
--      否则编辑页加载表单、详情页点"重新加载"都会重复计数，
--      而且 GET 带副作用会破坏幂等性、让代理缓存和爬虫预取放大计数。
--
--   2. 热度排序索引：
--        idx_status_vc      (status, view_count)
--        idx_type_status_vc (type, status, view_count)
--      沿用项目既有的"等值列在前、排序列在后"约定，
--      MySQL 才能直接按索引顺序输出、省掉 filesort。
--      注：InnoDB 的二级索引末尾隐式带着主键，
--      所以 (status, view_count) 实际等价于 (status, view_count, id)，
--      ORDER BY view_count DESC, id DESC 依然走索引。
--
--   3. listing_favorite：
--        uk_fav_user_listing (user_id, listing_id) 唯一键 → 幂等收藏的最后一道防线
--        idx_fav_listing     (listing_id)          → 统计"这条信息被多少人收藏"
--        idx_fav_user_ct     (user_id, create_time)→ "我的收藏"分页排序
--      外键都带 ON DELETE CASCADE：信息被物理删除时收藏行自动清理。
--      （Service 层仍会显式删一遍，保证测试库无外键时行为一致）
--
-- 注意：
--   1. ALTER TABLE 会锁表，数据量大时建议在低峰期执行。
--   2. 本脚本**非幂等**：重复执行会因为列/表已存在而报错，跑一次即可。
--   3. 验证是否生效：
--        SHOW COLUMNS FROM listing LIKE 'view_count';
--        SHOW TABLES LIKE 'listing_favorite';
--        EXPLAIN SELECT * FROM listing
--          WHERE status = 1 ORDER BY view_count DESC, id DESC LIMIT 10;
--      期望看到 key = idx_status_vc、Extra 里没有 "Using filesort"。
-- ============================================================================

USE xiaoyao;

-- 1. 浏览量列
ALTER TABLE listing
    ADD COLUMN view_count INT NOT NULL DEFAULT 0 COMMENT '浏览量：每次打开详情页 +1'
    AFTER status;

-- 2. 热度排序索引
ALTER TABLE listing
    ADD INDEX idx_status_vc (status, view_count),
    ADD INDEX idx_type_status_vc (type, status, view_count);

-- 3. 收藏表
CREATE TABLE listing_favorite (
    id          BIGINT          NOT NULL AUTO_INCREMENT COMMENT '收藏记录ID',
    user_id     BIGINT          NOT NULL COMMENT '收藏人ID',
    listing_id  BIGINT          NOT NULL COMMENT '被收藏的信息ID',
    create_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_fav_user_listing (user_id, listing_id),
    KEY idx_fav_listing (listing_id),
    KEY idx_fav_user_ct (user_id, create_time),
    CONSTRAINT fk_fav_user    FOREIGN KEY (user_id)    REFERENCES sys_user (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_fav_listing FOREIGN KEY (listing_id) REFERENCES listing (id)  ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='信息收藏表';
