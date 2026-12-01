# 助农商城

面向买家、农户和管理员的农产品电商系统，采用 Spring Boot + Vue 构建，后端为模块化单体。已实现普通交易、平台采购与自营秒杀、沙箱支付、发货收货、评价和售后退款的核心业务闭环。

## 核心功能

| 模块 | 当前实现 |
| --- | --- |
| 认证与权限 | 注册登录、JWT、记住登录、密码修改与旧令牌撤销；USER/FARMER/ADMIN/SUPER_ADMIN、角色及资源所有权校验 |
| 买家商城 | 分类与搜索、商品详情、真实销量、购物车、按农户拆单、订单列表与详情 |
| 用户中心 | 地址与默认地址、收藏、个人资料、账号安全、评价、退款及退货退款申请 |
| 农户工作台 | 入驻申请、商品提交审核、修改与上下架、图片上传、本人订单物流发货及采购处理 |
| 管理员后台 | 农户与商品审核、销售统计和排行、售后审批、操作审计；超级管理员创建管理员 |
| 平台采购 | 报价、农户接受或拒绝、发货、验收入库、拒收退回、资金冻结结算与流水 |
| 库存管理 | 农户库存、平台可用库存、活动冻结库存、订单锁定库存与库存流水 |
| 平台秒杀 | 活动创建/发布/结束/取消、Lua 原子预占、一人一单、异步下单、请求查询、幂等与失败补偿 |
| 交易履约 | 普通订单待支付、沙箱支付及超时关闭、取消回库存、物流信息、确认收货、评价及退款 |

普通订单：购物车结算 → 待支付 → 沙箱支付成功 → 待发货 → 发货 → 确认收货；付款前可取消并恢复库存。平台秒杀使用独立平台库存，成功后直接进入待发货，不创建支付单；秒杀收入不会自动转入采购资金。

## 异步秒杀

默认链路：Redis Lua 原子预占库存与买家资格 → 短数据库事务扣减活动余量、保护订单库存并写入请求记录 → 本地发件箱发布 RabbitMQ 消息 → 消费者幂等创建订单 → 前端轮询结果。

- `seckill_rush_requests` 同时保存请求结果和待发布消息，状态为 `PENDING`、`QUEUED`、`SUCCESS`、`FAILED`。
- 消息持久化；发布确认同时检查 ACK 和退回消息，失败按指数退避重发。
- 消费者通过请求行锁与活动买家唯一约束防止重复下单；重试耗尽进入死信补偿，补偿暂时失败会退避后重新入队。
- 活动结束或取消仅回收未售库存，已经受理的请求仍可完成；失败会补偿数据库与 Redis 库存。旧失败消息不能撤销买家新请求的预占。
- 设置 `AGROMALL_SECKILL_ASYNC_ENABLED=false` 可回退同步 `SeckillService.rush`。切换前应让已有异步请求处理完毕。

| 接口 | 行为 |
| --- | --- |
| `POST /api/seckill/{id}/rush` | 异步返回 HTTP 202、`requestId` 和真实请求状态；受理不等于已创建订单 |
| `GET /api/seckill/requests/{requestId}` | 当前买家查询该请求，成功时返回订单信息 |
| `GET /api/seckill/{id}/my-request` | 当前买家查询活动中的最新请求 |

## 技术栈与目录

- 后端：Java 21、Spring Boot 3.5、Spring Security、JWT、MyBatis Plus、Flyway
- 前端：Vue 3、TypeScript、Composition API、Pinia、Axios、Vite、Vitest
- 基础设施：MySQL 8、Redis 7、RabbitMQ；Maven 3.9、Node.js 22

```text
助农商城/
├── backend/          后端、Flyway 迁移与 Java 测试
├── frontend/         Vue 前端与 Vitest 测试
├── tests/            已有压测及只读对账工具
├── docs/             设计、验收和交接文档
├── docker-compose.yml
└── .env.example      配置示例
```

## 本地启动

首次在项目根目录复制配置；已有 `.env` 时保留现有文件：

```powershell
Copy-Item .env.example .env
```

将数据库、Redis、RabbitMQ 密码及 JWT、沙箱支付密钥替换为本地配置。JWT 密钥至少 32 字节。所有 `replace-with-...` 都是占位值。

准备 MySQL、Redis 和 RabbitMQ。已有本机服务时直接连接，避免相同端口重复启动。Compose 仅提供 MySQL 8.4 和 Redis 7.4：

```powershell
docker compose up -d
docker compose ps
```

RabbitMQ 需要另外安装或启动，并创建项目账号及 `agromall_dev`、`agromall_test` 两个虚拟主机，授予账号对应虚拟主机的配置、读、写权限。应用会声明持久化交换机、普通队列及死信队列。默认连接端口为 `5672`。

开发数据库默认为 `agromall_new`。测试前另行创建 `agromall_new_test` 并授权；Compose 默认只创建 `AGROMALL_DB_NAME` 指定的开发库。

在后端终端从项目根目录执行：

```powershell
cd backend
mvn spring-boot:run '-Dspring-boot.run.profiles=dev'
```

后端默认 profile 为 `dev`，在 `backend` 目录启动时读取项目根目录 `.env`。Flyway 自动执行迁移，当前为 **V14**：V13 增加交易履约、评价、售后、重置凭证和管理员审计；V14 增加异步秒杀请求及发件箱。升级已有数据库前先备份；保留原迁移文件及历史记录。V12 会结束同一商品上冲突的已发布旧活动并释放其未售库存。

在前端终端从项目根目录执行：

```powershell
cd frontend
npm ci
npm run dev
```

| 入口 | 地址 |
| --- | --- |
| 买家商城 | <http://localhost:5173/> |
| 农户工作台 | <http://localhost:5173/farmer> |
| 管理员后台 | <http://localhost:5173/admin> |

前端将 `/api` 和 `/uploads` 代理到后端 `8080`。默认 MySQL 为 `3306`、Redis 为 `6379`。登录页提供买家、农户和管理员通道，后台需要对应角色。普通注册只创建 USER；农户通过审核后登录，管理员通过受控流程初始化，超级管理员可创建普通管理员。项目没有默认管理员密码。

## 环境隔离与配置

| Profile | 默认数据库 | Redis key 前缀 | RabbitMQ 虚拟主机 | 图片目录（相对 backend） |
| --- | --- | --- | --- | --- |
| dev | `agromall_new` | `agromall:new:dev:` | `agromall_dev`，可配置 | `uploads/products`，可配置 |
| test | `agromall_new_test` | `agromall:new:test:` | `agromall_test` | `uploads/test-products` |
| prod | 显式配置 | 显式配置 | 显式配置 | 显式配置持久化目录 |

测试连接可使用 `AGROMALL_TEST_DB_URL`、`AGROMALL_TEST_DB_USERNAME`、`AGROMALL_TEST_DB_PASSWORD`、`AGROMALL_TEST_REDIS_HOST`、`AGROMALL_TEST_REDIS_PORT`、`AGROMALL_TEST_REDIS_PASSWORD`、`AGROMALL_TEST_REDIS_KEY_PREFIX` 单独配置。数据库密码和 Redis 密码未单独配置时取对应开发配置；测试 URL 和 Redis 前缀必须保持隔离。RabbitMQ 测试连接使用项目账号及固定测试虚拟主机。

普通测试关闭自动消息发布和监听；真实 RabbitMQ 集成测试会显式开启并操作测试虚拟主机中的专用队列。运行测试时不要同时在该测试环境开展人工验收或压测。

| 秒杀环境变量 | 默认值 | 用途 |
| --- | --- | --- |
| `AGROMALL_SECKILL_ASYNC_ENABLED` | `true` | 使用异步抢购接口 |
| `AGROMALL_SECKILL_PUBLISHER_ENABLED` | `true` | 开启本地发件箱扫描（test 默认关闭） |
| `AGROMALL_SECKILL_PUBLISH_SCAN_MS` | `50` | 扫描间隔（毫秒） |
| `AGROMALL_SECKILL_PUBLISH_BATCH_SIZE` | `200` | 单批发布数量 |

生产环境设置 `SPRING_PROFILES_ACTIVE=prod`，显式配置：

- `AGROMALL_DB_URL`、`AGROMALL_DB_USERNAME`、`AGROMALL_DB_PASSWORD`
- `AGROMALL_REDIS_HOST`、`AGROMALL_REDIS_PORT`、`AGROMALL_REDIS_PASSWORD`、`AGROMALL_REDIS_KEY_PREFIX`
- `AGROMALL_RABBITMQ_HOST`、`AGROMALL_RABBITMQ_PORT`（默认 5672）、`AGROMALL_RABBITMQ_USERNAME`、`AGROMALL_RABBITMQ_PASSWORD`、`AGROMALL_RABBITMQ_VHOST`
- `AGROMALL_JWT_SECRET`、`AGROMALL_SANDBOX_PAYMENT_SECRET`、`AGROMALL_UPLOAD_PRODUCT_DIR`

## 测试与验收

完整后端测试需要真实 MySQL、Redis、RabbitMQ。在 `backend` 目录执行：

```powershell
mvn '-Dspring.profiles.active=test' test
```

在 `frontend` 目录执行：

```powershell
npm run test -- --run
npm run build
```

在项目根目录执行：

```powershell
git diff --check
git status --short
```

本次提交前的全量测试结果见[当前交接](docs/handoff/current-project-handoff.md)。回归覆盖支付、真实销量、物流、评价、退款、权限、请求幂等、库存恢复和消息补偿；真实 RabbitMQ 测试包含 100 位买家抢购 50 件商品以及补偿重试恢复。

以下为项目维护者提供的本机 HTTP 验收记录，本次提交检查未重跑 500/1000 人 HTTP 压测：

| 指标 | 500 人 | 1000 人 |
| --- | --- | --- |
| 初始库存 / 成功订单 | 250 / 250 | 500 / 500 |
| 正常售罄拒绝 | 250 | 500 |
| 网络错误、5xx、订单失败 | 0 | 0 |
| 全部请求提交完成 | 1.863 秒 | 2.721 秒 |
| 全部订单处理完成 | 5.219 秒 | 9.653 秒 |
| P95 响应时间 | 1.798 秒 | 2.595 秒 |

该记录报告无超卖、重复订单或库存不一致，重复提交幂等正常，普通队列和死信队列最终为 0；临时测试数据已清理。上述结果仅代表当时的本机部署，不能作为固定生产容量。

更多验收步骤：[商品目录](docs/testing/phase-2-product-catalog.md)、[购物车与普通订单](docs/testing/phase-3-cart-orders.md)、[采购与秒杀](docs/testing/phase-4-seckill.md)。

## 使用边界与后续优化

- 支付和退款使用内置沙箱，不产生真实扣款或原路退款；真实支付渠道与渠道对账需另行接入。
- 物流已保存承运商、运单号及发货时间，承运商实时轨迹同步需要外部服务。
- 忘记密码在 dev/test 返回开发用重置凭证；prod 不返回凭证，短信或邮件投递仍需接入。生产必须启用 prod profile。
- 上线前按部署环境配置连接池、线程池、消费并发、限流、监控及容量参数，并重新压测。
- `.env`、真实密码和密钥、JWT、上传文件、本地压测输出、日志、IDE 文件以及 `target`、`node_modules`、`dist` 均不得提交。
