# 逍遥

游戏交易集市平台 — 玩家可以发布售卖信息、求购信息，浏览和搜索商品，支持 PC 网页端和手机网页端。

---

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 21 · Spring Boot 3.2.12 · Spring Security 6（Session + Cookie 认证） |
| 持久层 | MyBatis-Plus 3.5.7 · MySQL 8 |
| 校验 | Jakarta Bean Validation（含自定义校验器） |
| 文档 | SpringDoc OpenAPI 2.3.0（Swagger UI） |
| 前端 | Vue 3 · TypeScript 5.3 · Vite 5 · Ant Design Vue 4 · Pinia · Vue Router · axios |
| 测试 | JUnit 5 · Mockito · H2 内存库 · Spring MockMvc |

---

## 环境要求

- **JDK 21**（项目用到虚拟线程，21 是硬性下限）
- **Maven 3.9+**
- **Node.js 18+**
- **MySQL 8**

---

## 快速开始

### 1. 建库并导入表结构

```bash
mysql -u root -p
```

```sql
CREATE DATABASE xiaoyao DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

然后依次执行：

```bash
mysql -u root -p xiaoyao < backend/src/main/resources/db/schema.sql
mysql -u root -p xiaoyao < backend/src/main/resources/db/data.sql
```

> `schema.sql` 里是 `DROP TABLE IF EXISTS`，**重复执行会清空数据**。
> 已有数据的老库升级索引请改用
> [`db/migration-v2-indexes.sql`](backend/src/main/resources/db/migration-v2-indexes.sql)；
> 升级浏览量 / 收藏功能请用
> [`db/migration-v3-views-favorites.sql`](backend/src/main/resources/db/migration-v3-views-favorites.sql)；
> 升级"已售出"功能请用
> [`db/migration-v4-sold.sql`](backend/src/main/resources/db/migration-v4-sold.sql)。

**不想手敲 mysql 命令的话**，也可以让程序自己建库导表 —— 它会读
`application-dev.yml` 里的连接信息，你不需要在任何地方再输一次口令：

```bash
cd backend
mvn test -Dtest=DevDatabaseSetupTest -Dexcluded.test.groups=none
```

> 同样会 DROP TABLE。只适合"库还不存在"的首次初始化。
> 顺带说明：项目**没有**配 `spring.sql.init`，启动时不会自动建表 ——
> 库没建好时后端会直接以 `Unknown database 'xiaoyao'` 拒绝启动，
> 而前端通过 Vite 代理看到的是**一片 500**，很容易误判成后端代码有问题。

### 2. 配置数据库连接

编辑 [`backend/src/main/resources/application-dev.yml`](backend/src/main/resources/application-dev.yml)，
把 `username` / `password` 改成你本机的 MySQL 账号。默认是 `root` / `123456`。

### 3. 启动后端

```bash
cd backend
mvn spring-boot:run
```

后端跑在 `http://localhost:8080`。

> 上传的图片按**代码位置**定位，统一落在 `backend/uploads/`，与从哪个目录启动无关
> （详见「上传目录不跟着"当前工作目录"跑」）。

### 4. 启动前端

```bash
cd frontend
npm install
npm run dev
```

前端跑在 `http://localhost:5173`，`/api` 和 `/uploads` 会由 Vite 代理到 8080。

### 5. 登录后台

初始数据里只有一个管理员账号：

| 用户名 | 密码 |
|---|---|
| `wangcheng` | `wangcheng666` |

登录后访问 `/admin` 进入管理后台。**首次登录后请立即修改密码。**

> 已经建过库的老环境不用重跑 `data.sql`：`DataInitializer` 启动时会自动把历史
> `admin` 账号迁移成 `wangcheng` 并设置初始密码；如果账号已存在，则不会覆盖你改过的密码。

### 6. 造点演示数据（可选）

库刚建好时是空的，首页只会显示"暂无相关信息"。想让界面看起来像在跑：

```bash
cd backend
mvn test -Dtest=DevDataSeedTest -Dexcluded.test.groups=none
```

会写入 10 个分类、8 个演示账号、31 条信息（覆盖售卖/求购、已隐藏、已删除、带图片、账号类等分支），
并在 `backend/uploads/listings/demo/` 生成 12 张占位图，让详情页的图片画廊能真正打开。

演示账号统一密码 `password123`，用 `demo_player01` ～ `demo_player08` 登录即可体验
"我的发布"、编辑、删除等本人操作。

> 可重复执行：每次先删掉 `demo_` 开头的账号及其信息再重建，不会碰你自己注册的数据，
> 也不会重复累加。它只写数据、不改表结构。

---

## 生产部署

生产配置是 `application-prod.yml`（`SPRING_PROFILES_ACTIVE=prod` 激活），
数据库密码等敏感项全部通过环境变量注入。

部署到云服务器的完整步骤（Nginx 同源反代、systemd 服务、上传目录、HTTPS）
见 **[deploy/README.md](deploy/README.md)**；一份可直接复制执行的命令清单见
**[deploy/DEPLOY-COMMANDS.md](deploy/DEPLOY-COMMANDS.md)**。`deploy/` 下的文件是模板，
需要手动复制到服务器对应位置后才生效。

---

## 常用命令

### 后端

```bash
cd backend

mvn test                 # 跑全部单元/集成测试（H2 内存库，不碰 MySQL）
mvn test-compile         # 只编译
mvn spring-boot:run      # 本地启动
mvn clean package        # 打包成 jar
```

### 前端

```bash
cd frontend

npm run dev              # 开发服务器（热更新）
npm run build            # 类型检查 + 生产构建，产物在 dist/
npm run preview          # 预览构建产物
```

---

## 接口文档

Swagger UI 只在 **dev 环境**开启（生产默认关闭，避免把完整攻击面清单公开出去）。

启动后端后访问：

- Swagger UI — <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON — <http://localhost:8080/v3/api-docs>

**使用方式**：本项目用 Session + Cookie 认证，不是 JWT。
先在 Swagger UI 里调 `POST /api/auth/login`，浏览器会存下 `JSESSIONID`，
之后所有接口自动带上，不需要手动填 Token。

---

## 统一响应格式

所有接口都返回同一结构：

```json
{ "code": 200, "message": "成功", "data": {} }
```

**注意：业务错误也是 HTTP 200**，靠 `code` 区分（4xx 表示业务失败）。
只有 Spring Security 过滤器链拦下的未登录 / 越权才是真正的 HTTP 401 / 403。

前端在 [`src/utils/request.ts`](frontend/src/utils/request.ts) 统一解包这个结构并弹错误提示。

---

## 项目结构

```
XiaoYao/
├── backend/
│   └── src/
│       ├── main/
│       │   ├── java/com/xiaoyao/
│       │   │   ├── config/        # 安全、MyBatis-Plus、OpenAPI、慢 SQL 拦截器
│       │   │   ├── controller/    # 4 个控制器：认证 / 信息 / 分类 / 管理后台
│       │   │   ├── dto/           # 请求入参（带校验注解）
│       │   │   ├── entity/        # 数据库实体
│       │   │   ├── exception/     # 全局异常处理器
│       │   │   ├── mapper/        # MyBatis-Plus Mapper
│       │   │   ├── service/       # 业务逻辑
│       │   │   ├── validation/    # 自定义校验器（联系方式、图片路径）
│       │   │   └── vo/            # 响应出参
│       │   └── resources/
│       │       ├── db/            # schema.sql / data.sql / 索引迁移脚本
│       │       └── application*.yml
│       └── test/java/com/xiaoyao/
│           ├── config/            # 安全头、慢 SQL、OpenAPI 测试
│           ├── controller/        # 接口集成测试（MockMvc）
│           ├── loadtest/          # 压测工具（默认不参与 mvn test）
│           ├── service/           # 业务逻辑测试
│           ├── support/           # 测试基类
│           └── validation/        # 自定义校验器测试
├── frontend/
│   └── src/
│       ├── api/                   # axios 接口封装 + TS 类型
│       ├── components/            # 可复用组件（卡片、表单、图片预览…）
│       ├── router/                # 路由表 + 守卫 + 标题管理
│       ├── stores/                # Pinia 状态（登录用户、收藏覆盖层）
│       ├── utils/                 # axios 实例与响应拦截器
│       └── views/                 # 页面
└── specs/001-game-trading-marketplace/   # 需求、计划、任务、接口契约
```

---

## 关键设计说明

### 列表接口的批量加载

列表里每条信息都要带分类名和发布者昵称。朴素写法是"遍历每一条各查一次"，
一页 20 条就是 41 条 SQL（N+1）。实际做法是把本页涉及的 id 收集起来，
用 `selectBatchIds` 一次捞回 —— **查询次数恒为 3，与页大小无关**。
[`ListingBatchLoadTest`](backend/src/test/java/com/xiaoyao/service/ListingBatchLoadTest.java)
用 Mockito spy 直接数调用次数：`selectBatchIds` 各 1 次、`selectById` 0 次。

### 联系方式为什么在列表里看不到

详情页把联系方式藏在"点击查看联系方式"按钮后面，目的就是防止被爬虫批量抓取。
如果列表接口照样把 `contact` 明文吐出去，那道按钮就只是装饰。
所以 `ListingSummaryVO.contact` 上标了 `@JsonInclude(NON_NULL)`，
公开列表里这个键整个消失，只有"我的发布"和管理后台才带上。

### 索引设计

```
idx_type_status (type, status, create_time)
idx_status_ct   (status, create_time)
idx_user_id_ct  (user_id, create_time)
idx_status_vc      (status, view_count)          -- 热度排序
idx_type_status_vc (type, status, view_count)    -- 带类型筛选的热度排序
```

等值列在前、排序列在后，MySQL 才能直接走索引的有序输出、省掉 filesort。

收藏表 `listing_favorite` 的索引：

```
uk_fav_user_listing (user_id, listing_id)  -- 唯一键，同时是收藏幂等的最后一道防线
idx_fav_listing      (listing_id)          -- 单独按 listing_id 过滤走不了上面的最左列
idx_fav_user_ct      (user_id, create_time) -- "我的收藏"按收藏时间倒序分页
```

已知限制：关键词搜索用的是 `LIKE '%kw%'`，前缀带通配符走不上 `idx_title`。
彻底解决需要全文索引，不在当前范围。
热度排序叠加 `categoryId` / `keyword` 筛选时同样会 filesort（同性质）。

### 上传安全

客户端自报的 `Content-Type` 是可以随便写的，所以除了白名单之外还校验**文件头魔数**
（JPEG `FF D8 FF`、PNG `89 50 4E 47`、WEBP `RIFF…WEBP`）。
把 HTML 改名成 `.jpg` 传上来会被拒绝。

图片路径也做了约束：只允许 `/uploads/listings/` 下的 jpg/jpeg/png/webp，
禁路径穿越、禁外链。否则客户端可以把外链塞进 `images` 字段，
每个打开详情页的访客都会被第三方统计到 IP 和浏览行为。

### 上传目录不跟着"当前工作目录"跑

图片目录以前是用 `System.getProperty("user.dir")` 算的，而它是**进程的当前工作目录**，
不是代码所在目录：

| 启动方式 | `user.dir` | 结果 |
|---|---|---|
| `cd backend && mvn spring-boot:run` | `backend/` | ✓ 对 |
| 在 IDE 里点"运行" | **项目根目录** | ✗ 图片写到根目录的 `uploads/` |

两个目录对不上，表现就是**接口返回的图片路径完全正常，页面上却全是破图** ——
因为 `/uploads/**` 的静态映射找的是另一个目录。

现在统一由 [`UploadPaths`](backend/src/main/java/com/xiaoyao/util/UploadPaths.java) 解析：
从代码所在位置（`target/classes` 或打包后的 jar）往上找到含 `pom.xml` 的**后端模块目录**，
上传根目录固定为 `backend/uploads/`，与从哪儿启动无关。
写文件和静态映射用的是同一个解析结果（一条 assertion 守在 `UploadPathsTest` 里）。

部署时想换位置，设系统属性 `xiaoyao.upload.dir` 或环境变量 `XIAOYAO_UPLOAD_DIR`
（绝对路径即可），不必改代码。

顺带修掉一个小毛病：访问不存在的图片以前会落到兜底异常处理器，
返回 **HTTP 200 + `code: 500`"系统繁忙"**，`<img>` 拿到一段 JSON 只能显示破图，
和"后端挂了"长得一模一样。现在回真正的 **HTTP 404**。

### 安全响应头

`SecurityConfig` 显式声明了 `X-Content-Type-Options`、`X-Frame-Options`、
`Referrer-Policy`、`Permissions-Policy`、`Content-Security-Policy`。
写出来而不是依赖默认值，是为了让它们在版本升级时不会悄悄变化。

### 频率限制

| 接口 | 维度 | 配额 |
|------|------|------|
| 登录 | 账号 | 10 次 / 10 分钟（成功即清零） |
| 注册 | 客户端 IP | 5 次 / 1 小时 |
| 发布信息 | 用户 | 5 次 / 10 分钟 |
| 上传图片 | 用户 | 30 次 / 10 分钟 |
| 记录浏览 | 客户端 IP | 60 次 / 1 分钟 |

超限返回 **HTTP 429** + `Retry-After`，实现在
[`RateLimitService`](backend/src/main/java/com/xiaoyao/service/RateLimitService.java)（滑动窗口）。

> 状态在 JVM 内存里，单实例有效。多实例部署需要换成 Redis。
> 注册按 IP 计次依赖 `X-Forwarded-For`，生产环境需确保网关会覆写而不是追加它。

### 为什么封面是竖版

本项目是**手游**交易站，用户上传的几乎都是竖屏截图（约 9:19.5）。
列表封面用 3:4、详情页主图用 `object-fit: contain`，
就是为了让截图的上下两部分（角色、装备面板、聊天记录）不被裁掉。

### 浏览量与收藏

**浏览量走独立接口 `POST /api/listings/{id}/view`，不塞进 `GET /api/listings/{id}`。**
GET 一旦有副作用就不再幂等：编辑页加载表单也要 GET 同一条信息（作者每次编辑给自己刷一次），
详情页还有"重新加载"按钮（失败重试重复计数），爬虫预取也会放大计数。
拆成 POST 之后，"打开一次详情页 = 记一次"这条规则才成立。
口径是**每次打开 +1**：不做 session 去重、不排除作者、刷新页面再计一次。

**热度排序只按浏览量，不掺收藏数。**
排序键一旦是表达式，MySQL 就只能 filesort，索引完全用不上；
纯浏览量排序可以走 `(status, view_count)` 索引的有序输出。
收藏数照常展示，只是不参与排序。

**列表页的 Mapper 调用次数从 3 变成 4（未登录）/ 5（已登录）**：
列表 + 分类 + 发布者 + 收藏数聚合（+ 当前用户的收藏状态）。
关键性质没变 —— **恒定，与页大小无关**，不是 N+1。
收藏数用一条 `GROUP BY listing_id` 聚合查询，
当前用户收藏了哪些用一条 `WHERE user_id = ? AND listing_id IN (...)` 查询。
（[`ListingBatchLoadTest`](backend/src/test/java/com/xiaoyao/service/ListingBatchLoadTest.java) 用 Mockito spy 数调用次数守着这条线。）

**"我的收藏"先 JOIN 再分页。**
如果先分页收藏表再回表查 listing，前 12 条收藏里有 3 条指向已删信息时，
`total` 会虚高、第 2 页还会错位。后端先 `JOIN listing ... AND l.status = 1` 过滤，
COUNT 和数据查询用同一套 WHERE，总数 = 实际能显示的条数。

**收藏记录清理是双保险**：数据库层有 `ON DELETE CASCADE` 外键，
Service 层在物理删除时还显式删一遍 —— 测试库（H2）没有外键，两边行为必须一致。

**`favorited` 是三态的**：未登录时后端**不下发**这个键（`@JsonInclude(NON_NULL)`），
已登录未收藏是 `false`，已收藏是 `true`。
前端判断必须写 `=== true` —— `undefined` 和 `false` 在真值判断下都是"假"，
分不清就没法决定"点心形时要不要跳登录页"。

**收藏状态在前端是"会话内"的**：Pinia 的
[`favorite` store](frontend/src/stores/favorite.ts) 只记本次会话里被显式切换过的 ID，
作为接口返回值的覆盖层。不缓存整个收藏列表 —— 那需要额外的接口、
登录后拉一次、登出清理、跨设备同步，为一颗心形的即时反馈成本太高。
登出时必须清空（`stores/user.ts` 的 `logout()` 里调 `useFavoriteStore().clear()`），
否则下一个登录的人会看到上一个用户的收藏心形。

### 已售出 / 重新上架

`listing.status` 有四个取值：`0-已删除`、`1-正常`、`2-已隐藏`、`3-已售出`。
"已售出"是作者主动标记的信息终结状态，求购类信息在前端显示为"已成交"。

- 接口：`PUT /api/listings/{id}/sold` 标记，`DELETE /api/listings/{id}/sold` 重新上架。
  两个都是幂等的，且都要求作者本人（非作者返回 403）。已删除 / 已隐藏的信息不能标记。
- 公开列表的查询恒为 `status = 1`，所以标记后自然从列表消失；
  `GET /api/listings/{id}` 则允许 `status = 1 或 3`，从收藏夹或历史链接点进来不会 404。
- 详情页显示"已售出"标签、售出时间，并收起联系方式；
  "我的信息"和后台管理都能看到 `status = 3`，作者可以重新上架。
- "我的收藏"的 JOIN 条件改为 `status IN (1, 3)`：用户收藏时它还在售，
  直接让它消失会让收藏夹看起来少了东西，保留并标上"已售出"更符合预期。
- `sold_time` 记录售出时间，重新上架时清空。浏览量自增 SQL 仍限定 `status = 1`，
  已售出的信息不再累计浏览量。

---

## 性能

`GET /api/listings` 的 SLO：**100 并发下 p95 < 200ms、p99 < 500ms**。

两套压测工具（JUnit 虚拟线程版跑在进程内，k6 版是独立进程），
详见 [`specs/001-game-trading-marketplace/loadtest/README.md`](specs/001-game-trading-marketplace/loadtest/README.md)。

```bash
mvn -f backend/pom.xml test -Dtest=ListingsLoadTest -Dexcluded.test.groups=none
```

压测使用**独立的 `xiaoyao_loadtest` 库**，不会碰到开发库 `xiaoyao`。
跑完可以手动清理：

```sql
DROP DATABASE xiaoyao_loadtest;
```

最近一次实测（2 万条数据、100 并发、每人 20 次请求、思考时间 50ms）：

| 场景 | p95 | p99 | 吞吐 | 错误 |
|---|---|---|---|---|
| 默认列表 | 176.9 ms | 256.6 ms | 629 req/s | 0 |
| 带 `type=1` 筛选 | 188.2 ms | 230.2 ms | 588 req/s | 0 |

慢 SQL 超过 `sql.slow-threshold-ms`（默认 500ms）会打 WARN 日志，
见 [`SlowSqlInterceptor`](backend/src/main/java/com/xiaoyao/config/SlowSqlInterceptor.java)。

---

## 已知限制

- 关键词搜索走 `LIKE '%kw%'`，无法利用索引（见上文）
- 热度排序（`sort=hot`）只按浏览量，不掺收藏数；叠加分类 / 关键词筛选时仍会 filesort（见上文）
- Ant Design Vue 目前是**全量引入**（`app.use(Antd)`），`ant-design` 那个 chunk 约 1.29 MB（gzip 393 kB）。
  改成按需引入需要引入 `unplugin-vue-components` / `unplugin-auto-import`，属于依赖变更，尚未实施
- 图片存本地磁盘（`backend/uploads/listings/`，可用 `XIAOYAO_UPLOAD_DIR` 覆盖），
  未接入对象存储，横向扩容需要先解决这一点
- `tsconfig.json` 的 `baseUrl` 在新版 TypeScript 里有废弃提示。
  项目锁定 TS 5.3.3（`vue-tsc 1.8` 不兼容更高版本），该提示只出现在 IDE 里，
  不影响 `npm run build`

---

## 前端组件库约定（Ant Design Vue 4）

从 Element Plus 迁移过来后，有几处 API 差异容易踩，写在这里备查：

| 场景 | Element Plus | Ant Design Vue 4 |
|---|---|---|
| 双向绑定 | `v-model` | `v-model:value`（表单控件统一用 value） |
| 表单字段绑定 | `<el-form-item prop="x">` | `<a-form-item name="x">` |
| 表单触发校验 | 规则里写 `trigger: 'blur'` | 表单项上写 `validate-trigger="blur"` |
| 自定义校验器 | `callback(new Error(...))` | `return Promise.reject(new Error(...))` |
| 加载遮罩 | `v-loading` 指令 | `<a-spin :spinning>` 包裹 |
| 表格 | `<el-table-column>` 子组件 | `:columns` 数组 + `#bodyCell` 插槽 |
| 弹窗开关 | `v-model` | `v-model:open` |
| 标签语义色 | `type="primary"` | `color="blue"` |
| 确认框 | `ElMessageBox.confirm`（取消时 reject） | `Modal.confirm`（只有回调，没有 Promise） |

最后一条尤其危险：`Modal.confirm` 在用户点"取消"时既不 resolve 也不 reject，
直接 `await` 会立刻拿到 modal 实例（真值），**确认逻辑被跳过、删除照常执行**。
项目里统一用 [`src/utils/confirm.ts`](frontend/src/utils/confirm.ts) 的 `confirmDialog()`，
它把这层语义包成了 `Promise<boolean>`，调用方写 `if (!await confirmDialog(...)) return` 即可。
