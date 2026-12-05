-- ============================================================================
-- 迁移脚本 v2：优化 listing 表索引
-- ----------------------------------------------------------------------------
-- 什么时候跑：
--   只有"用旧版 schema.sql 建过库"的数据库需要跑一次。
--   新建库直接用最新的 db/schema.sql 即可，不用跑这个脚本。
--
-- 怎么跑：
--   mysql -u root -p xiaoyao < db/migration-v2-indexes.sql
--
-- 改了什么：
--   idx_type_status (type, status)          → (type, status, create_time)
--   idx_user_id    (user_id)                → (user_id, create_time)
--   新增 idx_status_ct (status, create_time)
--
-- 为什么：
--   公开列表的查询形状是
--     WHERE status = 1 [AND type = ?] ORDER BY create_time DESC LIMIT ?
--   索引里把等值列（status / type）放前面、排序列（create_time）放最后，
--   MySQL 就能直接按索引顺序输出结果，省掉 filesort。
--   反过来（排序列在前、等值列在后）就用不上排序，得在内存里排一遍。
--
-- 注意：ALTER TABLE 会锁表，数据量大时建议在低峰期执行。
--   验证是否生效：EXPLAIN SELECT * FROM listing
--     WHERE status = 1 ORDER BY create_time DESC LIMIT 10;
--   期望看到 key = idx_status_ct、Extra 里没有 "Using filesort"。
-- ============================================================================

USE xiaoyao;

ALTER TABLE listing
    DROP INDEX idx_type_status,
    DROP INDEX idx_user_id,
    ADD INDEX idx_type_status (type, status, create_time),
    ADD INDEX idx_status_ct (status, create_time),
    ADD INDEX idx_user_id_ct (user_id, create_time);
