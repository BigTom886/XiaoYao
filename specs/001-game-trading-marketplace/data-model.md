# 数据模型：游戏交易集市平台

## 实体关系图

```
+--------+       1:N       +----------+
|  用户   | --------------- |   信息   |
+--------+                 +----------+
     |
     | 1:N
     v
+----------+
|   分类   |
+----------+
```

## 用户表 (sys_user)

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, 自增 | 用户ID |
| username | VARCHAR(32) | NOT NULL, UNIQUE | 用户名（登录用） |
| password | VARCHAR(128) | NOT NULL | 加密密码 (BCrypt) |
| nickname | VARCHAR(32) | NULL | 昵称（展示用，可重复） |
| contact | VARCHAR(128) | NOT NULL | 联系方式（QQ/微信/电话） |
| role | TINYINT | NOT NULL, DEFAULT 0 | 角色：0-用户, 1-管理员 |
| avatar | VARCHAR(256) | NULL | 头像URL |
| status | TINYINT | NOT NULL, DEFAULT 1 | 状态：0-禁用, 1-正常 |
| create_time | DATETIME | NOT NULL | 注册时间 |
| update_time | DATETIME | NOT NULL | 更新时间 |
| last_login_time | DATETIME | NULL | 最后登录时间 |

**索引**:
- UNIQUE INDEX `uk_username` (`username`)
- INDEX `idx_role` (`role`)
- INDEX `idx_status` (`status`)

## 信息表 (listing)

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, 自增 | 信息ID |
| type | TINYINT | NOT NULL | 类型：1-售卖, 2-求购 |
| category_id | BIGINT | NOT NULL, FK | 分类ID |
| title | VARCHAR(128) | NOT NULL | 标题 |
| description | TEXT | NOT NULL | 描述 |
| price | DECIMAL(12,2) | NOT NULL | 价格/预算 |
| images | VARCHAR(1024) | NULL | 图片路径，JSON数组 |
| contact | VARCHAR(128) | NOT NULL | 联系方式 |
| user_id | BIGINT | NOT NULL, FK | 发布者ID |
| server_name | VARCHAR(64) | NULL | 服务器名（游戏账号类） |
| account_level | INT | NULL | 等级（游戏账号类） |
| character_name | VARCHAR(64) | NULL | 角色名（游戏账号类） |
| status | TINYINT | NOT NULL, DEFAULT 1 | 状态：0-已删除, 1-正常, 2-已隐藏 |
| create_time | DATETIME | NOT NULL | 发布时间 |
| update_time | DATETIME | NOT NULL | 更新时间 |

**索引**:
- INDEX `idx_type_status` (`type`, `status`)
- INDEX `idx_category_id` (`category_id`)
- INDEX `idx_user_id` (`user_id`)
- INDEX `idx_title` (`title`) — 用于全文搜索
- INDEX `idx_create_time` (`create_time`) — 用于排序

## 分类表 (category)

| 字段 | 类型 | 约束 | 说明 |
|------|------|------|------|
| id | BIGINT | PK, 自增 | 分类ID |
| name | VARCHAR(32) | NOT NULL, UNIQUE | 分类名称 |
| icon | VARCHAR(128) | NULL | 图标URL/类名 |
| sort_order | INT | NOT NULL, DEFAULT 0 | 排序权重 |
| status | TINYINT | NOT NULL, DEFAULT 1 | 状态：0-禁用, 1-正常 |
| create_time | DATETIME | NOT NULL | 创建时间 |
| update_time | DATETIME | NOT NULL | 更新时间 |

**索引**:
- UNIQUE INDEX `uk_name` (`name`)
- INDEX `idx_sort_order` (`sort_order`)

## 初始数据

### 分类初始数据

```sql
INSERT INTO category (name, sort_order) VALUES
('宠物装备', 1),
('丹药', 2),
('游戏账号', 3),
('其他', 99);
```

### 管理员初始账号

```sql
INSERT INTO sys_user (username, password, nickname, contact, role)
VALUES ('admin', '$2a$10$...', '管理员', 'admin@xiaoyao.com', 1);
```

## 状态流转

### 信息状态

```
正常(1) --[用户删除]--> 已删除(0)
正常(1) --[管理员隐藏]--> 已隐藏(2)
```

**说明**:
- 用户只能删除自己的信息（状态变为 0）
- 管理员可以隐藏信息（状态变为 2），隐藏后公众不可见
- 已删除和已隐藏的信息均不显示在公开列表中
- 管理员后台可查看所有状态的信息

## 物理删除策略

- 用户删除：软删除（状态置为 0），数据保留用于管理员审计
- 管理员删除：物理删除（从数据库移除），用于清理违规内容
- 图片文件：软删除时保留图片，物理删除时同步删除图片文件
