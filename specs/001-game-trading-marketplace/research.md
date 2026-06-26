# 技术调研：游戏交易集市平台

**日期**: 2026-06-25

## 技术栈决策

### 决策: 后端框架 — Spring Boot 3.2 + JDK 17

**理由**:
- JDK 17 是长期支持 (LTS) 版本，性能比 JDK 8 提升约 8-15%
- Spring Boot 3.x 使用 Jakarta EE 命名空间，是现代 Java 生态的标准
- 内置 Tomcat、自动配置、Actuator 监控，开箱即用
- Spring Security 6 提供更简洁的配置模型

**替代方案考虑**:
- Spring Boot 2.7 + JDK 8: 兼容性更好但已停止维护，不符合新项目长期规划
- Quarkus: 启动快、内存低，但生态和招聘成本较高
- Node.js/NestJS: 前端团队可全栈，但 Java 生态在数据处理和并发上更成熟

### 决策: ORM — MyBatis-Plus 3.5

**理由**:
- 在 MyBatis 基础上提供通用 CRUD，减少 80% 的重复 SQL
- 强大的分页插件、条件构造器 (QueryWrapper/LambdaQueryWrapper)
- 代码生成器可快速生成 Entity/Mapper/Service/Controller
- 对复杂 SQL 仍保留原生 MyBatis 的灵活性

**替代方案考虑**:
- JPA/Hibernate: 自动化程度高，但复杂查询和性能调优较困难
- 原生 MyBatis: 灵活但需要手写大量重复代码

### 决策: 安全框架 — Spring Security + Session

**理由**:
- 规格明确要求"基于会话的认证"和"7天过期"
- Spring Session 可配合 Redis 实现分布式会话 (预留扩展)
- 内置 CSRF 防护、登录/登出处理器
- 角色权限控制 (ROLE_USER / ROLE_ADMIN) 原生支持

**替代方案考虑**:
- JWT: 无状态更适合分布式，但需自行处理过期和刷新，与规格要求的 Session 不符
- Sa-Token: 国内流行的轻量级权限框架，但 Spring Security 生态更成熟

### 决策: 前端框架 — Vue 3 + Element Plus + Vite

**理由**:
- Vue 3 Composition API 提供更好的逻辑复用和 TypeScript 支持
- Element Plus 是 Element UI 的 Vue 3 版本，组件丰富、文档完善
- Vite 构建速度比 Webpack 快 10-100 倍，开发体验更好
- Pinia 状态管理比 Vuex 更轻量、TypeScript 支持更好

**替代方案考虑**:
- Vue 2 + Element UI: 传统方案但已进入维护模式，新项目不推荐使用
- React + Ant Design: 生态更庞大，但学习曲线较陡，团队已有 Vue 经验

### 决策: 数据库 — MySQL 8.0

**理由**:
- 用户明确要求 MySQL
- MySQL 8.0 支持窗口函数、CTE、JSON 类型，性能较 5.7 大幅提升
- utf8mb4 字符集完美支持中文和 emoji
- 社区庞大，运维工具成熟

## 关键依赖版本

| 依赖 | 版本 | 用途 |
|------|------|------|
| Spring Boot | 3.2.x | 后端框架 |
| MyBatis-Plus | 3.5.5 | ORM |
| MySQL Connector/J | 8.0 | 数据库驱动 |
| Spring Security | 6.2.x | 认证授权 |
| Lombok | 1.18.x | 减少样板代码 |
| Hutool | 5.8.x | Java 工具库 |
| Vue | 3.4.x | 前端框架 |
| Element Plus | 2.5.x | UI 组件库 |
| Vite | 5.x | 构建工具 |
| Pinia | 2.1.x | 状态管理 |
| Vue Router | 4.x | 路由管理 |
| Axios | 1.6.x | HTTP 客户端 |

## 图片存储方案

**决策**: 本地文件系统存储

- 上传目录: `uploads/listings/{yyyyMMdd}/{uuid}.{ext}`
- Spring Boot 配置静态资源映射: `/uploads/**` → `file:./uploads/`
- 图片访问 URL: `http://domain/uploads/listings/...`
- 生产环境建议配合 Nginx 反向代理静态资源

**预留扩展**: 未来可迁移到云存储 (OSS/COS)，只需修改上传逻辑，数据库中存储的 URL 保持不变。

## 会话管理方案

**决策**: Spring Security 默认 Session + Cookie

- Session 超时: 7天 (604800 秒)
- Cookie 配置: HttpOnly, SameSite=Lax
- 登录成功后返回用户信息，前端存储到 Pinia
- 登出时调用后端 `/api/auth/logout` 清除 Session

## 响应式方案

**决策**: Element Plus 内置响应式 + CSS Media Query

- PC (>1024px): 多列网格 (Element Plus 的 el-row/el-col)
- 平板 (768-1024px): 双列网格
- 手机 (<768px): 单列布局，导航折叠
- 使用 Element Plus 的 `<el-container>` 布局组件
