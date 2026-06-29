# 任务列表：游戏交易集市平台

**输入**: 设计文档来自 `/specs/001-game-trading-marketplace/`

**前置条件**: plan.md, spec.md, data-model.md, contracts/, research.md, quickstart.md

**测试**: 按宪章测试标准包含（测试金字塔，覆盖率 >= 70%）

**组织方式**: 任务按用户故事分组，以便每个故事可以独立实现和测试。

## 格式: `[ID] [P?] [Story] 描述`

- **[P]**: 可并行执行（不同文件，无依赖）
- **[Story]**: 该任务所属的用户故事（如 US1, US2, US3）
- 描述中包含确切的文件路径

---

## 阶段 1: 项目初始化（共享基础设施）

**目的**: 项目初始化和基础结构搭建

- [X] T001 创建后端项目结构：`backend/pom.xml`，包含 Spring Boot 3.2、MyBatis-Plus、Spring Security、MySQL 驱动依赖
- [X] T002 创建前端项目结构：`frontend/package.json`，包含 Vue 3、Element Plus、Vite、Pinia、Vue Router、Axios
- [X] T003 [P] 创建 `uploads/` 目录用于本地图片存储
- [X] T004 [P] 配置 `backend/src/main/resources/application.yml` 和 `application-dev.yml`，设置数据库和上传参数

---

## 阶段 2: 基础架构（阻塞性前置条件）

**目的**: 所有用户故事开始前必须完成的核心基础设施

**⚠️ 关键**: 此阶段完成前，不能开始任何用户故事开发

- [X] T005 [P] 创建数据库表：`sys_user`、`listing`、`category` 及索引（执行 data-model.md 中的 SQL）
- [X] T006 [P] 插入初始分类数据和管理员账号到数据库
- [X] T007 创建 `backend/src/main/java/com/xiaoyao/entity/User.java` — 用户实体，带 MyBatis-Plus 注解
- [X] T008 创建 `backend/src/main/java/com/xiaoyao/entity/Listing.java` — 信息实体，带 MyBatis-Plus 注解
- [X] T009 创建 `backend/src/main/java/com/xiaoyao/entity/Category.java` — 分类实体，带 MyBatis-Plus 注解
- [X] T010 创建 `backend/src/main/java/com/xiaoyao/mapper/UserMapper.java` — MyBatis-Plus 基础 Mapper（用户）
- [X] T011 创建 `backend/src/main/java/com/xiaoyao/mapper/ListingMapper.java` — MyBatis-Plus 基础 Mapper（信息）
- [X] T012 创建 `backend/src/main/java/com/xiaoyao/mapper/CategoryMapper.java` — MyBatis-Plus 基础 Mapper（分类）
- [X] T013 创建 `backend/src/main/java/com/xiaoyao/config/MyBatisPlusConfig.java` — MyBatis-Plus 分页插件、SQL 性能分析插件（打印慢查询 >100ms）、元对象处理器配置
- [ ] T014 创建 `backend/src/main/java/com/xiaoyao/config/SecurityConfig.java` — Spring Security 配置：公开端点放行、受保护路由需认证、BCrypt 密码编码器；配置 SQL 注入过滤规则（MyBatis-Plus 参数化查询已防护，额外配置输入字符黑名单）
- [ ] T015 创建 `backend/src/main/java/com/xiaoyao/config/WebMvcConfig.java` — 跨域配置和 `/uploads/**` 静态资源映射
- [ ] T016 创建 `backend/src/main/java/com/xiaoyao/vo/Result.java` — 统一 API 响应包装类（code, message, data）
- [ ] T017 创建 `backend/src/main/java/com/xiaoyao/exception/GlobalExceptionHandler.java` — 全局异常处理器，返回统一错误响应，隐藏内部堆栈信息
- [ ] T018 创建 `frontend/src/utils/request.ts` — Axios 实例，配置基础 URL、请求/响应拦截器、错误处理
- [ ] T019 创建 `frontend/src/stores/user.ts` — Pinia 状态管理，用户认证状态
- [ ] T020 创建 `frontend/src/router/index.ts` — Vue Router 配置，含认证/管理员路由守卫
- [ ] T020a [P] 创建 `backend/src/test/java/com/xiaoyao/config/TestConfig.java` — 测试基础配置和工具类
- [ ] T020b [P] 添加 `backend/pom.xml` 测试依赖：JUnit 5、Mockito、Spring Security Test、H2（内存数据库用于测试）

**检查点**: 基础架构就绪 — 数据库表已创建、基础实体和 Mapper 已配置、安全和 API 基础设施已就位

---

## 阶段 3: 用户故事 1 - 浏览商品列表 (优先级: P1) 🎯 MVP

**目标**: 访客无需登录即可浏览公开信息，支持分类筛选、关键词搜索和分页。

**独立测试**: 打开首页，验证列表加载、测试分类筛选、关键词搜索、分页导航。无需登录。

### 用户故事 1 测试

- [ ] T021t [P] [US1] 创建 `backend/src/test/java/com/xiaoyao/service/ListingServiceTest.java` — 单元测试：分页查询、分类筛选、关键词搜索、空结果处理
- [ ] T022t [P] [US1] 创建 `backend/src/test/java/com/xiaoyao/controller/ListingControllerTest.java` — 集成测试：`GET /api/listings` 和 `GET /api/listings/{id}` 接口响应、分页参数、非法输入

### 用户故事 1 实现

- [ ] T021 [P] [US1] 创建 `backend/src/main/java/com/xiaoyao/service/CategoryService.java` — 查询所有正常分类
- [ ] T022 [P] [US1] 创建 `backend/src/main/java/com/xiaoyao/service/ListingService.java` — 分页查询公开信息，按类型/分类/关键词筛选；关键词搜索使用 MySQL `LIKE CONCAT('%', keyword, '%')` 匹配标题和描述（配合 `idx_title` 索引），预留 Elasticsearch 扩展接口
- [ ] T023 [P] [US1] 创建 `backend/src/main/java/com/xiaoyao/controller/CategoryController.java` — `GET /api/categories` 接口
- [ ] T024 [US1] 创建 `backend/src/main/java/com/xiaoyao/controller/ListingController.java` — `GET /api/listings` 和 `GET /api/listings/{id}` 接口
- [ ] T025 [P] [US1] 创建 `frontend/src/api/listing.ts` — 获取信息列表和分类的 API 函数
- [ ] T026 [P] [US1] 创建 `frontend/src/views/home/ListingList.vue` — 首页：信息卡片、分类筛选标签、搜索栏、分页
- [ ] T027 [US1] 创建 `frontend/src/components/ListingCard.vue` — 可复用的信息卡片组件，展示标题、价格、分类、时间
- [ ] T028 [US1] 在 ListingList.vue 中实现响应式网格布局：多列（PC）、双列（平板）、单列（手机）

**检查点**: 此时用户故事 1 应可独立运行和测试。访客可以浏览、筛选、搜索和分页查看信息。

---

## 阶段 4: 用户故事 2 - 用户注册与登录 (优先级: P1)

**目标**: 玩家可以注册、登录和登出。仅在发布和管理信息时需要认证。

**独立测试**: 完成注册流程、登录、验证会话保持、登出。验证未认证用户访问受保护页面时被重定向。

### 用户故事 2 测试

- [ ] T030t [P] [US2] 创建 `backend/src/test/java/com/xiaoyao/service/UserServiceTest.java` — 单元测试：注册用户名唯一性校验、密码 BCrypt 加密、登录验证成功/失败
- [ ] T031t [P] [US2] 创建 `backend/src/test/java/com/xiaoyao/controller/AuthControllerTest.java` — 集成测试：注册、登录、登出、未认证访问受保护端点返回 401

### 用户故事 2 实现

- [ ] T029 [P] [US2] 创建 `backend/src/main/java/com/xiaoyao/dto/RegisterRequest.java` 和 `LoginRequest.java` — 认证请求 DTO；在 DTO 上添加 `@Valid` 和 `@Pattern(regexp="^(?=.*[a-zA-Z])(?=.*\\d).{8,}$")` 实现密码复杂度校验（统一所有密码验证逻辑，避免多处重复）
- [ ] T030 [P] [US2] 创建 `backend/src/main/java/com/xiaoyao/service/UserService.java` — 注册（校验用户名唯一性、BCrypt 加密）、登录验证
- [ ] T031 [US2] 创建 `backend/src/main/java/com/xiaoyao/controller/AuthController.java` — `POST /api/auth/register`、`POST /api/auth/login`、`POST /api/auth/logout`、`GET /api/auth/me`
- [ ] T032 [P] [US2] 创建 `frontend/src/api/auth.ts` — 注册、登录、登出、获取当前用户的 API 函数
- [ ] T033 [P] [US2] 创建 `frontend/src/views/user/Register.vue` — 注册表单，客户端验证复用与后端一致的密码规则
- [ ] T034 [P] [US2] 创建 `frontend/src/views/user/Login.vue` — 登录表单
- [ ] T035 [US2] 创建 `frontend/src/components/AppHeader.vue` — 导航栏显示登录/注册或用户头像及登出

**检查点**: 此时用户故事 1 和 2 应可独立运行。访客可以浏览；注册用户可登录和登出。

---

## 阶段 5: 用户故事 3 - 发布售卖信息 (优先级: P1)

**目标**: 登录用户可以通过选择分类、填写标题、描述、价格、上传图片和提供联系方式来发布售卖信息。

**独立测试**: 登录，进入发布页面，填写表单，提交，验证新信息出现在公开列表中。

### 用户故事 3 测试

- [ ] T037t [P] [US3] 创建 `backend/src/test/java/com/xiaoyao/service/FileStorageServiceTest.java` — 单元测试：图片类型验证、大小限制、非法文件拒绝
- [ ] T038t [P] [US3] 创建 `backend/src/test/java/com/xiaoyao/mapper/ListingMapperTest.java` — 单元测试：MyBatis-Plus 基础 CRUD、分页查询正确性

### 用户故事 3 实现

- [ ] T036 [P] [US3] 创建 `backend/src/main/java/com/xiaoyao/dto/ListingRequest.java` — 创建/更新信息的 DTO
- [ ] T037 [P] [US3] 扩展 `ListingService.java` — `createListing` 方法，关联当前用户，验证必填字段
- [ ] T038 [US3] 在 `ListingController.java` 中添加 `POST /api/listings` — 需认证的信息发布接口
- [ ] T039 [US3] 创建 `backend/src/main/java/com/xiaoyao/service/FileStorageService.java` — 上传图片保存到 `uploads/listings/{date}/{uuid}.{ext}`，验证类型（JPEG/PNG/WEBP）和大小（<=5MB）
- [ ] T040 [US3] 在 `ListingController.java` 中添加 `POST /api/listings/{id}/images` — 多文件图片上传
- [ ] T041 [P] [US3] 更新 `frontend/src/api/listing.ts` — 添加 `createListing` 和 `uploadImages` 函数
- [ ] T042 [P] [US3] 创建 `frontend/src/views/listing/CreateListing.vue` — 售卖发布表单：分类选择、标题、描述、价格、图片上传（最多5张）、联系方式、游戏账号类条件字段（服务器、等级、角色）
- [ ] T043 [US3] 创建 `frontend/src/components/ImageUploader.vue` — 可复用的图片上传组件，支持预览和删除

**检查点**: 此时用户故事 1、2、3 应可运行。用户可以浏览和发布售卖信息。

---

## 阶段 6: 用户故事 4 - 发布求购信息 (优先级: P2)

**目标**: 登录用户可以发布求购信息，包含预算价格和物品描述。

**独立测试**: 登录，进入求购发布页面，填写表单，提交，验证求购信息出现在求购专区。

### 用户故事 4 实现

- [ ] T044 [US4] 复用 `ListingRequest.java` 和 `ListingService.createListing` — 传入 `type=2` 表示求购
- [ ] T045 [US4] 复用 `POST /api/listings` 接口 — 前端发送 `type: 2`
- [ ] T046 [US4] 创建 `frontend/src/views/listing/CreateWanted.vue` — 求购发布表单：分类、描述、预算价格、联系方式（复用 CreateListing 组件）
- [ ] T047 [US4] 更新 `frontend/src/views/home/ListingList.vue` — 添加类型筛选标签（"全部"/"售卖"/"求购"）

**检查点**: 用户故事 1-4 可运行。平台同时支持售卖和求购信息。

---

## 阶段 7: 用户故事 5 - 管理与删除自己的信息 (优先级: P2)

**目标**: 用户可以查看和删除自己的信息。权限校验阻止删除他人的信息。

**独立测试**: 登录，查看"我的发布"页面，验证展示所有个人信息，删除一条，确认已消失。尝试通过 API 删除他人信息 — 预期返回 403。

### 用户故事 5 实现

- [ ] T048 [US5] 扩展 `ListingService.java` — `getMyListings(userId, page, size)`、`deleteMyListing(id, userId)` 含所有权验证
- [ ] T049 [US5] 在 `ListingController.java` 中添加 `GET /api/listings/my` 和 `DELETE /api/listings/{id}`
- [ ] T050 [P] [US5] 创建 `frontend/src/views/user/MyListings.vue` — 用户信息的表格/网格展示，含删除按钮和确认对话框
- [ ] T051 [US5] 在 `frontend/src/router/index.ts` 和导航栏中添加"我的发布"路由和链接

**检查点**: 用户故事 1-5 可运行。用户对自己的内容拥有完整的增删查权限。

---

## 阶段 8: 用户故事 6 - 管理后台 (优先级: P2)

**目标**: 管理员可以审核所有信息、隐藏或删除违规内容、管理分类，并查看统计数据。

**独立测试**: 以管理员身份登录，访问 `/admin`，验证仪表板加载，隐藏一条信息，确认它从公众视野消失。添加分类，验证出现在公开筛选中。

### 用户故事 6 实现

- [ ] T052 [P] [US6] 扩展 `ListingService.java` — 管理员方法：`getAllListings`（任意状态）、`hideListing(id)`、`physicalDelete(id)`
- [ ] T053 [P] [US6] 扩展 `CategoryService.java` — `addCategory`、`updateCategory`、`deleteCategory`
- [ ] T054 [P] [US6] 创建 `backend/src/main/java/com/xiaoyao/service/StatisticsService.java` — 聚合查询：总信息数、用户数、按分类统计、近7天发布数
- [ ] T055 [US6] 创建 `backend/src/main/java/com/xiaoyao/controller/AdminController.java` — `GET /api/admin/listings`、`PUT /api/admin/listings/{id}/hide`、`DELETE /api/admin/listings/{id}`、`GET /api/admin/statistics`、分类增删改接口
- [ ] T056 [US6] 更新 `SecurityConfig.java` — `/api/admin/**` 端点要求 `ROLE_ADMIN` 角色
- [ ] T057 [P] [US6] 创建 `frontend/src/api/admin.ts` — 管理员 API 函数
- [ ] T058 [P] [US6] 创建 `frontend/src/views/admin/AdminLayout.vue` — 管理后台布局，含侧边栏导航
- [ ] T059 [P] [US6] 创建 `frontend/src/views/admin/Dashboard.vue` — 统计卡片和图表
- [ ] T060 [P] [US6] 创建 `frontend/src/views/admin/ListingManage.vue` — 所有信息表格，含隐藏/删除操作
- [ ] T061 [P] [US6] 创建 `frontend/src/views/admin/CategoryManage.vue` — 分类增删改表格
- [ ] T062 [US6] 更新 `frontend/src/router/index.ts` — 添加 `/admin/*` 路由，带管理员角色守卫

**检查点**: 管理后台可运行。内容治理能力已启用。

---

## 阶段 9: 用户故事 7 - 响应式多端适配 (优先级: P2)

**目标**: 平台在 PC（>=1024px）和手机（<768px）上提供一致且可用的体验。

**独立测试**: 使用浏览器开发者工具切换视口。验证布局适配、手机端导航折叠、触摸目标尺寸合适。

### 用户故事 7 实现

- [ ] T063 [P] [US7] 创建 `frontend/src/assets/styles/responsive.scss` — 媒体查询断点和响应式工具类
- [ ] T064 [US7] 更新 `frontend/src/views/home/ListingList.vue` — 应用响应式网格类
- [ ] T065 [US7] 更新 `frontend/src/components/AppHeader.vue` — 手机端汉堡菜单，PC 端水平导航
- [ ] T066 [US7] 更新所有表单页面（Login.vue、Register.vue、CreateListing.vue、CreateWanted.vue）— 手机端全宽输入，PC 端限制宽度
- [ ] T067 [US7] 测试并修复手机端触摸目标尺寸（最小 44x44px）
- [ ] T067a [P] [US7] 添加无障碍支持：为所有交互元素添加 `aria-label`、表单关联 `label`、确保颜色对比度 >= 4.5:1、支持键盘导航（Tab 顺序合理）

**检查点**: 平台在所有目标设备尺寸上可用且视觉正确。

---

## 阶段 10: 用户故事 8 - 信息详情与联系 (优先级: P3)

**目标**: 用户可以点击某条信息查看完整详情并查看发布者的联系方式。

**独立测试**: 从列表中点击任意信息卡片，验证所有字段展示，联系信息可获取。

### 用户故事 8 实现

- [ ] T068 [US8] 创建 `frontend/src/views/listing/ListingDetail.vue` — 详情页：标题、描述、价格、图片（带预览）、发布者信息、联系信息（带复制按钮）
- [ ] T069 [US8] 更新 `frontend/src/router/index.ts` — 添加 `/listing/:id` 路由
- [ ] T070 [US8] 更新 `ListingCard.vue` — 使整张卡片或标题可点击，链接到详情页
- [ ] T071 [P] [US8] 创建 `frontend/src/components/ImagePreview.vue` — 图片画廊/灯箱组件，支持查看多张图片

**检查点**: 所有用户故事可独立运行。核心集市流程完成。

---

## 阶段 11: 完善与跨功能优化

**目的**: 影响多个用户故事的改进项

- [ ] T072 [P] 添加表单验证反馈：内联错误消息、提交按钮加载状态，覆盖所有表单
- [ ] T073 [P] 添加空状态：当信息列表/搜索结果为空时显示友好的"暂无信息"提示
- [ ] T074 在信息列表和详情页添加异步数据加载的骨架屏/加载动画
- [ ] T075 [P] 实现 SEO 基础：meta 标签、语义化 HTML 标题层级
- [ ] T076 添加前端错误页面（404 未找到），用于无效的信息 ID 或路由
- [ ] T077 [P] 后端统一输入验证：DTO 上添加 `@Valid` 注解、自定义验证器（图片类型、联系方式格式）；密码复杂度已在 T029 DTO 中实现，此处不再重复
- [ ] T078 [P] XSS 防护：前端转义输出、清理用户生成的内容；后端配置 Spring Security HTTP 头（X-Content-Type-Options、X-Frame-Options）
- [ ] T079 配置数据库连接池（HikariCP）并添加慢查询日志
- [ ] T080 添加项目 `README.md`，包含项目搭建说明
- [ ] T081 [P] 集成 SpringDoc OpenAPI（Swagger）：添加 `springdoc-openapi-starter-webmvc-ui` 依赖，配置 API 文档分组，确保所有 Controller 自动生成文档
- [ ] T082 [P] 性能测试：使用 JMeter 或 k6 编写负载测试脚本，验证 `GET /api/listings` 在 100 并发下 p95 < 200ms、p99 < 500ms
- [ ] T083 [P] 数据库性能优化：验证所有 MyBatis-Plus 查询无 N+1 问题；`ListingService` 中使用 `JOIN` 或 `selectBatchIds` 避免循环查询；确认 `idx_type_status`、`idx_create_time` 索引生效
- [ ] T084 [P] 前端性能优化：图片懒加载、路由懒加载（`component: () => import(...)`）、Element Plus 按需导入、配置 Vite `rollup-plugin-visualizer` 分析包大小

---

## 依赖关系与执行顺序

### 阶段依赖

- **初始化（阶段 1）**: 无依赖 — 可立即开始
- **基础架构（阶段 2）**: 依赖初始化完成 — 阻塞所有用户故事
- **用户故事（阶段 3-10）**: 均依赖基础架构阶段完成
  - US1（浏览）和 US2（认证）相互独立，可并行
  - US3（发布售卖）依赖 US2（需要登录）
  - US4（发布求购）复用 US3 基础设施，可与 US5 并行
  - US5（管理删除）依赖 US3（需要有信息可管理）
  - US6（管理后台）依赖 US1-US5（需要数据展示）
  - US7（响应式）可与任何故事并行
  - US8（详情页）依赖 US1（需要从列表进入）
- **完善（阶段 11）**: 依赖所有用户故事完成

### 用户故事内部

- 模型/实体 在 服务 之前
- 服务 在 控制器/接口 之前
- 后端 API 在 前端页面 之前
- 核心实现 在 集成 之前

### 并行机会

- 同一故事内的后端和前端任务通常可并行（后端 API + 前端页面）
- 基础架构完成后 US1 和 US2 可并行开发
- US3 完成后 US4 和 US5 可并行开发
- 管理后台（US6）前端可与其后端并行
- 响应式优化（US7）可伴随任何故事进行

---

## 实现策略

### MVP 优先（用户故事 1 + 2 + 3）

1. 完成 阶段 1: 初始化
2. 完成 阶段 2: 基础架构
3. 完成 阶段 3: US1（浏览列表）
4. 完成 阶段 4: US2（注册登录）
5. 完成 阶段 5: US3（发布售卖）
6. **停止并验证**: 测试核心集市流程 — 浏览、注册、登录、发布
7. 如就绪则部署/演示

### 增量交付

1. 初始化 + 基础架构 → 基础就绪
2. 添加 US1 → 独立测试 → 部署/演示（访客可以浏览了！）
3. 添加 US2 → 独立测试 → 部署/演示（用户可以注册了！）
4. 添加 US3 → 独立测试 → 部署/演示（MVP 完成！）
5. 添加 US4 → 独立测试 → 部署/演示（求购信息！）
6. 添加 US5 → 独立测试 → 部署/演示（内容管理！）
7. 添加 US6 → 独立测试 → 部署/演示（管理后台！）
8. 添加 US7 → 独立测试 → 部署/演示（响应式！）
9. 添加 US8 → 独立测试 → 部署/演示（详情页！）
10. 完善 → 最终交付

### 多人并行策略

基础架构完成后，多人可并行：

- **开发者 A**: US1（浏览）+ US8（详情）
- **开发者 B**: US2（认证）+ US3（发布售卖）+ US4（发布求购）
- **开发者 C**: US5（管理）+ US6（管理后台）
- **开发者 D**: US7（响应式）全页面 + 完善

---

## 备注

- [P] 任务 = 不同文件，无未完成任务的依赖
- [Story] 标签将任务映射到特定用户故事以便追溯
- 每个用户故事应可独立完成和测试
- 每个任务或逻辑组后提交代码
- 可在任何检查点停止以独立验证故事
- 总任务数: 93
- 每故事任务数: US1=10, US2=9, US3=10, US4=4, US5=4, US6=11, US7=6, US8=4
- 测试任务数: 8（后端单元测试 5 + 集成测试 3）
- 性能任务数: 4（负载测试、N+1 防护、前端优化、慢查询监控）
- 安全任务数: 4（SQL 注入防护、XSS 防护、输入验证、Security 头）
