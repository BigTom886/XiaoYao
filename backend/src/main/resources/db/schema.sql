-- 逍遥 - 游戏交易集市平台数据库初始化脚本
-- 执行前请先创建数据库: CREATE DATABASE xiaoyao DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE xiaoyao;

-- ----------------------------
-- 用户表
-- ----------------------------
DROP TABLE IF EXISTS sys_user;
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
DROP TABLE IF EXISTS category;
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
DROP TABLE IF EXISTS listing;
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
    status          TINYINT         NOT NULL DEFAULT 1 COMMENT '状态：0-已删除, 1-正常, 2-已隐藏',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_type_status (type, status),
    KEY idx_category_id (category_id),
    KEY idx_user_id (user_id),
    KEY idx_title (title),
    KEY idx_create_time (create_time),
    CONSTRAINT fk_listing_category FOREIGN KEY (category_id) REFERENCES category (id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_listing_user FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='信息表';
