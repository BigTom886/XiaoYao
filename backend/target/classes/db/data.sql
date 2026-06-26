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
-- 用户名: admin
-- 密码: admin123 (BCrypt加密后)
-- ----------------------------
INSERT INTO sys_user (username, password, nickname, contact, role, status)
VALUES (
    'admin',
    '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5EO',
    '管理员',
    'admin@xiaoyao.com',
    1,
    1
);
