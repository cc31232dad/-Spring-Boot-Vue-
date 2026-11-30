# 助农商城

面向买家、农户和管理员的农产品电商系统，采用 Spring Boot + Vue 构建，后端为模块化单体。目前已具备主要业务代码，仍在完善交易流程和验收。

## 功能状态

| 模块 | 当前实现 |
| --- | --- |
| 认证与权限 | 注册登录、JWT、USER/FARMER/ADMIN 角色和资源所有权校验；农户申请与管理员审核 |
| 买家商城 | 商品目录、搜索与分类、商品详情、购物车、按农户拆单、订单查询、取消与确认收货 |
| 用户中心 | 地址与默认地址、收藏、个人资料、密码和手机号修改 |
| 农户工作台 | 商品创建与修改、提交审核、上下架、拒绝原因查看、商品图片上传、本人订单发货及采购处理 |
| 管理员后台 | 农户审核、商品审核、基础数量统计、平台资金及流水、采购、库存、秒杀活动和平台订单管理 |
| 平台采购 | 管理员报价、农户接受或拒绝、发货、验收入库、拒收退回、资金冻结与结算、库存流水 |
| 平台秒杀 | 独立平台库存、活动草稿/发布/结束/取消、Redis Lua 预留、一人一单、失败补偿、买家取消与平台发货 |
| 图片与环境 | 桌面拖拽/点击及移动端相册上传；dev/test/prod 配置、Redis 前缀及上传目录隔离 |
| 沙箱支付 | 支付单创建与复用、HMAC 回调验签、幂等处理、模拟成功/失败和过期关闭 |

平台业务流程：管理员创建采购 → 农户接受并发货 → 管理员验收入库 → 发布平台秒杀 → 买家抢购 → 管理员发货 → 买家确认收货。采购接受时扣减农户库存并冻结资金；平台商品使用独立库存。当前平台秒杀成功后直接生成待发货订单，不创建支付单。

## 当前限制与待完善项

- **销量**：首页“已售”由商品 ID 按固定公式生成，尚未接入真实订单统计，不会随成交自动增加。
- **普通订单与支付**：普通订单目前也直接进入待发货，而支付接口只接受待支付订单，交易与支付流程仍需统一。支付渠道仅为内置沙箱，不产生真实扣款；微信、支付宝、渠道对账及退款尚未接入。
- **物流、评价与售后**：订单发货主要更新状态，物流单号和轨迹仍为占位；评价按钮仅显示提示；买家售后申请及退款流程尚未实现。
- **账户与安全**：退出后业务缓存未统一清理，换账号存在显示旧资料的路径；修改密码未撤销其他设备的旧 JWT；忘记密码未接入，“记住我”尚未绑定实际行为。
- **管理扩展**：销售额、销量趋势、农户排行、管理员分级和操作审计仍待完善。
- **验收**：采购拒收退回、资金/库存不足、重复操作、活动取消与售罄、移动端和图片异常上传等场景仍需完成验收；分级并发压测及库存、订单对账尚未完成。

## 技术栈

- 后端：Java 21、Spring Boot 3.5、Spring Security、MyBatis Plus、Flyway
- 前端：Vue 3、TypeScript、Composition API、Pinia、Axios、Vite、Vitest
- 数据：MySQL 8、Redis 7、Redis Lua
- 本地依赖：Docker Compose 或本机 MySQL、Redis 服务

## 项目目录

```text
agricultural-mall/
├── backend/          Spring Boot 后端、Flyway 迁移与 Java 测试
├── frontend/         Vue 前端与 Vitest 测试
├── tests/            秒杀压测和只读对账脚本
├── docs/testing/     分阶段验收说明
├── docker-compose.yml
└── .env.example      本地配置示例
```

## 环境要求

- JDK 21
- Maven 3.9
- Node.js 22
- MySQL 8 和 Redis 7；使用容器启动时需要 Docker Compose

## 本地启动

在项目根目录首次复制配置；已有 `.env` 时保留现有配置：

```powershell
Copy-Item .env.example .env
```

编辑 `.env` 中的数据库、Redis 密码以及 JWT、沙箱支付密钥。JWT 密钥至少 32 字节，示例中的 `replace-with-...` 值需要替换。

使用容器启动依赖：

```powershell
docker compose up -d
docker compose ps
```

Compose 使用 MySQL 8.4 和 Redis 7.4，仅启动依赖服务。使用本机服务时，直接在 `.env` 配置连接信息；同一端口只启动一套服务。

在一个终端启动后端，命令从项目根目录开始：

```powershell
cd backend
mvn spring-boot:run '-Dspring-boot.run.profiles=dev'
```

后端默认 profile 为 `dev`；在 `backend` 目录启动时会读取项目根目录的 `.env`，Flyway 自动执行数据库迁移。

当前迁移版本为 V12。对于同一平台商品存在多个已发布活动的旧数据，V12 会将这些活动标为结束并释放活动冻结库存，保留订单与活动记录。升级已有数据库前先备份数据。

在另一个终端从项目根目录启动前端：

```powershell
cd frontend
npm ci
npm run dev
```

三端入口：

| 入口 | 地址 |
| --- | --- |
| 买家商城 | <http://localhost:5173/> |
| 农户工作台 | <http://localhost:5173/farmer> |
| 管理员后台 | <http://localhost:5173/admin> |

登录页区分买家、农户和管理员通道；后台入口需要对应角色。前端通过 Vite 将 `/api` 和 `/uploads` 代理到后端 `8080`。默认 MySQL 端口为 `3306`，Redis 为 `6379`。

## 环境配置

| Profile | 默认数据库 | Redis key 前缀 | 商品图片目录（相对 backend） |
| --- | --- | --- | --- |
| dev | `agromall` | `agromall:dev:` | `uploads/products`，可配置 |
| test | `agromall_test` | `agromall:test:` | `uploads/test-products` |
| prod | 显式配置 | 显式配置 | 显式配置持久化目录 |

测试前创建独立的 `agromall_test` 数据库并授予测试账号权限。Compose 默认只创建 `.env` 中 `AGROMALL_DB_NAME` 指定的数据库。测试连接可通过 `AGROMALL_TEST_DB_URL`、`AGROMALL_TEST_DB_USERNAME`、`AGROMALL_TEST_DB_PASSWORD`、`AGROMALL_TEST_REDIS_HOST`、`AGROMALL_TEST_REDIS_PORT`、`AGROMALL_TEST_REDIS_PASSWORD` 单独配置；测试数据库 URL 必须指向独立测试库。

在 `backend` 目录启动测试环境：

```powershell
mvn spring-boot:run '-Dspring-boot.run.profiles=test'
```

生产环境使用 `SPRING_PROFILES_ACTIVE=prod`，并显式配置：

`AGROMALL_DB_URL`、`AGROMALL_DB_USERNAME`、`AGROMALL_DB_PASSWORD`、`AGROMALL_REDIS_HOST`、`AGROMALL_REDIS_PORT`、`AGROMALL_REDIS_PASSWORD`、`AGROMALL_REDIS_KEY_PREFIX`、`AGROMALL_JWT_SECRET`、`AGROMALL_SANDBOX_PAYMENT_SECRET`、`AGROMALL_UPLOAD_PRODUCT_DIR`。

## 验证

在 `backend` 目录运行后端测试，显式指定 `test` profile。集成测试会写入测试数据库和 Redis，执行前确认隔离配置：

```powershell
mvn '-Dspring.profiles.active=test' test
```

在 `frontend` 目录运行前端测试和生产构建：

```powershell
npm run test -- --run
npm run build
```

提交前在项目根目录检查：

```powershell
git diff --check
git status --short
```

2026-11-30 对代码版本 `3d1e7ec` 的验证结果：前端 27 个测试文件、93 项测试通过，TypeScript 检查及生产构建通过；后端选跑 15 类纯单元测试、29 项通过。此次后端检查未连接 MySQL 或 Redis；全量数据库集成测试、最新浏览器边界验收及 10/50/100/1000 并发压测仍待完成。

分阶段验收说明：

- [商品目录验收](docs/testing/phase-2-product-catalog.md)
- [购物车与普通订单验收](docs/testing/phase-3-cart-orders.md)
- [秒杀验收](docs/testing/phase-4-seckill.md)

## 安全注意事项

- 密码、JWT、支付密钥、压测 Token 文件和 `.env` 只保存在本地或受控配置中。
- 普通注册仅创建买家账号；农户需要审核，管理员由受控初始化流程创建。项目不提供默认管理员密码。
- 客户端使用 Bearer token 认证；角色权限和资源所有权由后端校验。
- 开发、测试、生产使用各自的数据和配置；生产上传目录需要持久化。
- `node_modules`、`dist`、`target`、上传文件、本地数据库和运行日志均不提交到 Git。
