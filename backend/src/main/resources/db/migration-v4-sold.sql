-- ============================================================
-- 逍遥 - v4：新增"已售出"状态
-- ------------------------------------------------------------
-- 适用场景：已有数据的库升级（schema.sql 会 DROP TABLE，不要在有数据的库上跑）
--
-- 变更内容：
--   1. listing 表新增 sold_time 列 —— 记录售出时间，NULL 表示在售
--   2. status 列的注释补上 3-已售出
--
-- status 取值：0-已删除, 1-正常, 2-已隐藏, 3-已售出
-- 已售出的信息不会出现在公开列表里，但仍可通过详情链接访问（显示"已售出"）。
-- ============================================================

USE xiaoyao;

ALTER TABLE listing
    ADD COLUMN sold_time DATETIME NULL COMMENT '售出时间；NULL 表示在售' AFTER status,
    MODIFY COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0-已删除, 1-正常, 2-已隐藏, 3-已售出';
