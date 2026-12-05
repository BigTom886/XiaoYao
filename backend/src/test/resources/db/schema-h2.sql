-- ============================================================================
-- 测试专用建表脚本（H2 内存库，MODE=MySQL）
-- ----------------------------------------------------------------------------
-- 为什么不能直接用 src/main/resources/db/schema.sql？
--   主脚本是给 MySQL 8 用的，里面有 ENGINE=InnoDB、COMMENT='...'、KEY xxx(...)、
--   ON UPDATE CURRENT_TIMESTAMP 等 MySQL 专有语法，H2 无法解析。
--   所以测试环境维护一份等价的 H2 脚本，字段含义与主脚本保持一致。
--
-- 与主脚本的差异说明：
--   - description 用 VARCHAR(2000) 而非 TEXT（H2 的 TEXT 走 CLOB，读写路径不同，
--     且 DTO 里描述最长 2000 字符，VARCHAR 足够）
--   - update_time 不带 ON UPDATE（H2 无此语法），测试里不依赖它自动刷新
--   - **不建外键约束**（主脚本里的 fk_listing_category / fk_listing_user 在这里被去掉）
--     原因：有一条测试要验证"分类或发布者被删掉后，列表接口优雅退化为
--     '未分类' / '匿名玩家'"，这需要造出"listing 还在、父记录没了"的孤儿数据。
--     H2 没有 MySQL 的 ON DELETE RESTRICT/CASCADE 之外的开关联动开关，
--     而 SET REFERENTIAL_INTEGRITY 会顺带提交事务，导致测试数据泄漏到其它用例。
--     去掉外键后，这条测试可以直接删父记录，且事务回滚照常生效。
--     外键约束在生产建表脚本里是保留的；测试环境下"引用了不存在的分类"这类
--     错误由 Service 层的显式校验拦住（已有对应测试用例）。
--   - listing_favorite 同样不建外键 —— 所以"物理删除信息要清掉收藏记录"
--     这件事在 Service 层是显式做的（见 ListingService.physicalDelete），
--     不能指望数据库的 ON DELETE CASCADE 兜底。
-- ============================================================================

-- 清表顺序与主脚本保持一致（子表先删），H2 没有外键所以顺序其实不影响，
-- 但保持一致能避免两套脚本的差异在后续维护中变成真问题
DROP TABLE IF EXISTS listing_favorite;
DROP TABLE IF EXISTS listing;
DROP TABLE IF EXISTS category;
DROP TABLE IF EXISTS sys_user;

-- ---------------------------- 用户表 ----------------------------
CREATE TABLE sys_user (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username        VARCHAR(32)  NOT NULL,
    password        VARCHAR(128) NOT NULL,
    nickname        VARCHAR(32),
    contact         VARCHAR(128),
    role            TINYINT      NOT NULL DEFAULT 0,
    avatar          VARCHAR(256),
    status          TINYINT      NOT NULL DEFAULT 1,
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_login_time DATETIME,
    CONSTRAINT uk_username UNIQUE (username)
);

-- ---------------------------- 分类表 ----------------------------
CREATE TABLE category (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(32) NOT NULL,
    icon        VARCHAR(128),
    sort_order  INT         NOT NULL DEFAULT 0,
    status      TINYINT     NOT NULL DEFAULT 1,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_category_name UNIQUE (name)
);

-- ---------------------------- 信息表（售卖/求购） ----------------------------
CREATE TABLE listing (
    id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    type           TINYINT       NOT NULL,
    category_id    BIGINT        NOT NULL,
    title          VARCHAR(128)  NOT NULL,
    description    VARCHAR(2000) NOT NULL,
    price          DECIMAL(12,2),
    images         VARCHAR(1024),
    contact        VARCHAR(128)  NOT NULL,
    user_id        BIGINT        NOT NULL,
    server_name    VARCHAR(64),
    account_level  INT,
    character_name VARCHAR(64),
    status         TINYINT       NOT NULL DEFAULT 1,
    sold_time      DATETIME,
    view_count     INT           NOT NULL DEFAULT 0,
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 索引与主脚本 schema.sql 保持一致（等值列在前、排序列在后）
CREATE INDEX idx_listing_type_status   ON listing (type, status, create_time);
CREATE INDEX idx_listing_status_ct     ON listing (status, create_time);
CREATE INDEX idx_listing_status_vc     ON listing (status, view_count);
CREATE INDEX idx_listing_type_status_vc ON listing (type, status, view_count);
CREATE INDEX idx_listing_category      ON listing (category_id);
CREATE INDEX idx_listing_user_ct       ON listing (user_id, create_time);
CREATE INDEX idx_listing_title         ON listing (title);
CREATE INDEX idx_listing_create        ON listing (create_time);

-- ---------------------------- 收藏表 ----------------------------
CREATE TABLE listing_favorite (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    listing_id  BIGINT      NOT NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- 幂等收藏的最后一道防线：同一用户对同一条信息只能收藏一次
    CONSTRAINT uk_fav_user_listing UNIQUE (user_id, listing_id)
);

CREATE INDEX idx_fav_listing ON listing_favorite (listing_id);
CREATE INDEX idx_fav_user_ct ON listing_favorite (user_id, create_time);
