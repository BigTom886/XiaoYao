-- 逍遥 - 初始数据脚本

USE xiaoyao;

-- ----------------------------
-- 初始分类数据
-- ----------------------------
INSERT INTO category (name, sort_order) VALUES
('宠物装备', 1),
('丹药', 2),
('游戏账号', 3),
('其他', 99);

-- ----------------------------
-- 初始管理员账号
-- 用户名: wangcheng
-- 密码: wangcheng666 (BCrypt 加密后)
-- ⚠️ 首次登录后请立即修改密码。
--    已存在的旧库不用重跑本脚本，DataInitializer 会自动
--    把历史 admin 账号迁移成这个账号。
-- ----------------------------
INSERT INTO sys_user (username, password, nickname, contact, role, status)
VALUES (
    'wangcheng',
    '$2a$10$3TLt2pQNwd1do2GyPb/IseB9Fgeesv5r8KY4PKObb.YTkk6rOeP8m',
    '管理员',
    'admin@xiaoyao.com',
    1,
    1
);
