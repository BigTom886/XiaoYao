-- 逍遥 - 游戏交易集市平台数据库初始化脚本
-- 执行前请先创建数据库: CREATE DATABASE xiaoyao DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE xiaoyao;

-- ----------------------------
-- 清表（按外键依赖的"子表优先"顺序）
-- ----------------------------
-- 为什么集中放在最前面、且顺序不能乱：
--   MySQL 有外键时，先删被引用的表会报
--   "Cannot drop table 'listing' referenced by a foreign key constraint"。
--   依赖关系是 listing_favorite → listing → (category, sys_user)，
--   所以删除顺序必须与依赖方向相反：先子表，后父表。
DROP TABLE IF EXISTS listing_favorite;
DROP TABLE IF EXISTS listing;
DROP TABLE IF EXISTS category;
DROP TABLE IF EXISTS sys_user;

-- ----------------------------
-- 用户表
-- ----------------------------
CREATE TABLE sys_user (
    id              BIGINT          NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username        VARCHAR(32)     NOT NULL COMMENT '用户名（登录用，全局唯一）',
    password        VARCHAR(128)    NOT NULL COMMENT '加密密码（BCrypt）',
    nickname        VARCHAR(32)     NULL COMMENT '昵称（展示用，可重复）',
    contact         VARCHAR(128)    NULL COMMENT '联系方式（QQ/微信/电话，注册时可选，发布信息时必填）',
    role            TINYINT         NOT NULL DEFAULT 0 COMMENT '角色：0-用户, 1-管理员',
    avatar          VARCHAR(256)    NULL COMMENT '头像URL',
    status          TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：0-禁用, 1-正常',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    last_login_time DATETIME        NULL COMMENT '最后登录时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_role (role),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- ----------------------------
-- 分类表
-- ----------------------------
CREATE TABLE category (
    id          BIGINT          NOT NULL AUTO_INCREMENT COMMENT '分类ID',
    name        VARCHAR(32)     NOT NULL COMMENT '分类名称',
    icon        VARCHAR(128)    NULL COMMENT '图标URL/类名',
    sort_order  INT             NOT NULL DEFAULT 0 COMMENT '排序权重',
    status      TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：0-禁用, 1-正常',
    create_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_name (name),
    KEY idx_sort_order (sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='分类表';

-- ----------------------------
-- 信息表（售卖/求购）
-- ----------------------------
CREATE TABLE listing (
    id              BIGINT          NOT NULL AUTO_INCREMENT COMMENT '信息ID',
    type            TINYINT         NOT NULL COMMENT '类型：1-售卖, 2-求购',
    category_id     BIGINT          NOT NULL COMMENT '分类ID',
    title           VARCHAR(128)    NOT NULL COMMENT '标题',
    description     TEXT            NOT NULL COMMENT '描述',
    price           DECIMAL(12,2)   NULL COMMENT '价格/预算；NULL 表示面议',
    images          VARCHAR(1024)   NULL COMMENT '图片路径，JSON数组',
    contact         VARCHAR(128)    NOT NULL COMMENT '联系方式',
    user_id         BIGINT          NOT NULL COMMENT '发布者ID',
    server_name     VARCHAR(64)     NULL COMMENT '服务器名（游戏账号类）',
    account_level   INT             NULL COMMENT '等级（游戏账号类）',
    character_name  VARCHAR(64)     NULL COMMENT '角色名（游戏账号类）',
    status          TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：0-已删除, 1-正常, 2-已隐藏, 3-已售出',
    sold_time       DATETIME        NULL COMMENT '售出时间；NULL 表示在售',
    view_count      INT             NOT NULL DEFAULT 0 COMMENT '浏览量：每次打开详情页 +1',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    -- 索引设计说明（对应 tasks.md T083）：
    --   公开列表的查询形状是 `WHERE status = 1 [AND type = ?] ORDER BY create_time DESC LIMIT ?`
    --   等值列在前、排序列在后，MySQL 才能直接走索引的有序输出，省掉 filesort。
    --   idx_type_status      → 带类型筛选时用（type, status, create_time）
    --   idx_status_ct        → 不带类型筛选时用（status, create_time）
    --   idx_user_id_ct       → "我的发布"用（user_id, create_time）
    --   idx_create_time      → 统计接口的"近 N 天"范围扫描用
    --   idx_status_vc        → "热度"排序用（status, view_count）
    --   idx_type_status_vc   → 带类型筛选 + "热度"排序用（type, status, view_count）
    --   注：idx_title 只能服务前缀匹配（LIKE 'x%'），当前关键词用的是 %x%，
    --       走不上索引 —— 这是已知限制，彻底解决需要全文索引，不在 v1 范围。
    --   注：InnoDB 的二级索引末尾隐式带着主键，所以 (status, view_count)
    --       实际等价于 (status, view_count, id)，
    --       ORDER BY view_count DESC, id DESC 依然走索引、依然不用 filesort。
    KEY idx_type_status (type, status, create_time),
    KEY idx_status_ct (status, create_time),
    KEY idx_status_vc (status, view_count),
    KEY idx_type_status_vc (type, status, view_count),
    KEY idx_category_id (category_id),
    KEY idx_user_id_ct (user_id, create_time),
    KEY idx_title (title),
    KEY idx_create_time (create_time),
    CONSTRAINT fk_listing_category FOREIGN KEY (category_id) REFERENCES category (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_listing_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='信息表';

-- ----------------------------
-- 收藏表
-- ----------------------------
CREATE TABLE listing_favorite (
    id          BIGINT          NOT NULL AUTO_INCREMENT COMMENT '收藏记录ID',
    user_id     BIGINT          NOT NULL COMMENT '收藏人ID',
    listing_id  BIGINT          NOT NULL COMMENT '被收藏的信息ID',
    create_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (id),
    -- 唯一键：同一用户对同一条信息只能收藏一次。
    -- 它同时是幂等性的最后一道防线（并发重复插入靠它 + DuplicateKeyException 收口）
    UNIQUE KEY uk_fav_user_listing (user_id, listing_id),
    -- 必须单独建：uk_fav_user_listing 的最左列是 user_id，
    -- 单独按 listing_id 过滤（统计某条信息被多少人收藏）走不了这个索引
    KEY idx_fav_listing (listing_id),
    -- "我的收藏"分页排序用：WHERE user_id = ? ORDER BY create_time DESC
    KEY idx_fav_user_ct (user_id, create_time),
    CONSTRAINT fk_fav_user    FOREIGN KEY (user_id)    REFERENCES sys_user (id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_fav_listing FOREIGN KEY (listing_id) REFERENCES listing (id)  ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='信息收藏表';
