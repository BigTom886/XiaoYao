# 实现计划：游戏交易集市平台

**分支**: `001-game-trading-marketplace` | **日期**: 2026-06-25 | **规格**: [spec.md](spec.md)

**输入**: 功能规格说明 `specs/001-game-trading-marketplace/spec.md`

**技术决策**:
- 前端: Vue 3 + Element Plus + Vite + Pinia
- 后端: Spring Boot 3.x + JDK 17 + MyBatis-Plus + Spring Security (Session)
- 数据库: MySQL 8.0
- 图片存储: 本地文件系统

## 概要

构建一个游戏交易集市平台，支持玩家发布售卖/求购信息、浏览搜索、管理自己的信息，以及管理员后台。采用前后端分离架构，后端提供 RESTful API，前端提供响应式网页。

## 技术上下文

| 项目 | 选择 |
|------|------|
| **语言/版本** | Java 17 / Vue 3 (TypeScript) |
| **主要依赖** | Spring Boot 3.2, MyBatis-Plus 3.5, Element Plus 2.5, Pinia 2.1 |
| **存储** | MySQL 8.0 |
| **测试** | JUnit 5, Mockito (后端); Vitest (前端) |
| **目标平台** | Linux/Windows 服务器; 现代浏览器 |
| **项目类型** | Web 应用 (前后端分离) |
| **性能目标** | API p95 < 200ms, LCP < 2.5s |
| **约束** | 图片本地存储, 会话认证, 响应式设计 |
| **规模/范围** | 1万条信息以内, 100并发用户 |

## 宪法检查

*门禁: 必须在 Phase 0 研究前通过。Phase 1 设计后重新检查。*

| 原则 | 检查项 | 状态 |
|------|--------|------|
| I. 代码质量 | 单一职责分层 (Controller/Service/Mapper) | 通过 |
| I. 代码质量 | DRY — 通用逻辑提取到工具类/组件 | 通过 |
| II. 测试标准 | 单元测试覆盖 Service/Mapper; 集成测试覆盖 API | 规划中 |
| II. 测试标准 | 行覆盖率 >= 70%, 关键路径 >= 90% | 规划中 |
| III. UX 一致性 | Element Plus 统一设计系统; 响应式适配 | 通过 |
| III. UX 一致性 | API 统一返回格式; 错误信息友好 | 通过 |
| IV. 性能要求 | MyBatis-Plus 分页; 数据库索引; 图片压缩 | 规划中 |
| 安全 | Spring Security 权限控制; 输入验证; XSS 过滤 | 通过 |

## 项目结构

### 文档 (本功能)

```text
specs/001-game-trading-marketplace/
├── plan.md              # 本文件
├── research.md          # 技术调研
├── data-model.md        # 数据模型
├── quickstart.md        # 快速开始
├── contracts/           # API 契约
└── tasks.md             # 任务列表 (由 /speckit-tasks 生成)
```

### 源代码 (仓库根目录)

```text
backend/
├── src/
│   ├── main/
│   │   ├── java/com/xiaoyao/
│   │   │   ├── config/          # 配置类 (Security, MyBatis, Web)
│   │   │   ├── controller/      # REST API 控制器
│   │   │   ├── service/         # 业务逻辑
│   │   │   ├── mapper/          # MyBatis-Plus 数据访问
│   │   │   ├── entity/          # 实体类
│   │   │   ├── dto/             # 数据传输对象
│   │   │   ├── vo/              # 视图对象
│   │   │   ├── utils/           # 工具类
│   │   │   └── XiaoYaoApplication.java
│   │   └── resources/
│   │       ├── application.yml
│   │       ├── application-dev.yml
│   │       └── mapper/          # XML 映射文件 (如需要)
│   └── test/
│       └── java/com/xiaoyao/
└── pom.xml

frontend/
├── src/
│   ├── api/             # API 请求封装
│   ├── components/      # 公共组件
│   ├── views/           # 页面视图
│   │   ├── home/        # 首页/列表
│   │   ├── listing/     # 发布/详情
│   │   ├── user/        # 用户中心
│   │   └── admin/       # 管理后台
│   ├── router/          # 路由配置
│   ├── stores/          # Pinia 状态管理
│   ├── utils/           # 工具函数
│   ├── assets/          # 静态资源
│   └── App.vue
├── public/
├── index.html
├── vite.config.ts
├── tsconfig.json
└── package.json

uploads/                 # 本地图片存储目录
```

**结构决策**: 采用 Option 2 (Web 应用前后端分离)。backend/ 提供 RESTful API，frontend/ 提供 Vue 3 SPA。uploads/ 为本地图片存储目录，通过 Nginx/Spring 静态资源映射提供访问。

## 复杂度追踪

> **仅在宪法检查存在违规且需要说明理由时填写**

| 违规 | 为何需要 | 更简单的替代方案被拒原因 |
|------|----------|------------------------|
| 无 | — | — |
