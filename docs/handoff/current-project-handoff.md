# 助农商城当前项目交接

更新日期：2026-12-01。当前交付目录为 `C:\Users\chen\Desktop\助农商城`，分支 `main`，远程仓库 `cc31232dad/-Spring-Boot-Vue-`。原项目备份目录不参与本轮操作。

## 当前状态

核心交易和管理功能已接通：注册登录与四类角色、商品审核和目录、购物车及普通订单、真实销量、沙箱支付、发货收货、评价、退款及退货退款、平台采购与资金库存、管理员统计和审计。普通订单先待支付，平台秒杀直接进入待发货。数据库迁移为 V14。

异步秒杀使用 Redis Lua 预占、短事务库存保护与请求发件箱、RabbitMQ 持久化发布、幂等消费和结果轮询。请求状态为 `PENDING/QUEUED/SUCCESS/FAILED`，同步回退开关为 `AGROMALL_SECKILL_ASYNC_ENABLED=false`。

本次提交审查补充修复：

- 旧失败消息重投不能撤销同买家的新预占；Redis 补偿失败时回滚数据库失败状态，保留消息重试机会。
- 发布确认需同时满足 ACK 且没有退回消息，无法路由时继续重发。
- 死信补偿独立退避重试，耗尽一轮后重新入队，基础设施恢复后继续处理。
- 待审仅退款申请阻止发货，申请与发货通过订单行锁协调；仅退款审批必须仍处于待发货，已发货订单使用退货退款。
- 售后变更持有行锁，避免并发取消覆盖已退款状态。

## 本次验证

2026-12-01 提交前重新执行：

| 检查 | 结果 |
| --- | --- |
| 后端完整测试 | 167 项，0 失败、0 错误、0 跳过 |
| 前端测试 | 27 个文件、106 项通过 |
| TypeScript 与生产构建 | 通过 |
| 代码空白检查 | `git diff --check` 通过 |

后端使用真实 MySQL `agromall_new_test`、Redis 前缀 `agromall:new:test:`、RabbitMQ 虚拟主机 `agromall_test`。日志保存在本地被忽略的 `backend/.superpowers-backend-full.log`。新增异常路径测试先复现失败，再修复并通过全量回归。真实 RabbitMQ 测试包含 100 位买家抢购 50 件商品，以及死信补偿跨重试周期恢复。

维护者提供的 500/1000 位买家 HTTP 压测结果已在 [README](../../README.md#测试与验收) 记录，并明确来源；本次审查未重跑这两轮压测。

## 环境与复现

启动前配置根目录被忽略的 `.env`。数据库、Redis、RabbitMQ 密码及 JWT、支付密钥均由本地或部署环境提供，配置示例只保留占位值。测试资源显式导入本地配置，不依赖硬编码数据库、Redis 或 RabbitMQ 密码。

| 环境 | 数据库 | Redis 前缀 | RabbitMQ 虚拟主机 |
| --- | --- | --- | --- |
| dev | `agromall_new` | `agromall:new:dev:` | `agromall_dev` |
| test | `agromall_new_test` | `agromall:new:test:` | `agromall_test` |
| prod | 显式配置 | 显式配置 | 显式配置 |

开发环境连接参数允许覆盖。测试会操作测试虚拟主机专用队列，避免同时开展人工验收。Compose 仅提供 MySQL、Redis，RabbitMQ 需要单独准备项目账号和虚拟主机。完整启动、环境变量和迁移说明见 [README](../../README.md)。

后端目录执行：

```powershell
mvn '-Dspring.profiles.active=test' test
```

前端目录执行：

```powershell
npm run test -- --run
npm run build
```

项目根目录执行 `git diff --check` 和 `git status --short`。

## 后续事项

支付退款目前为沙箱；生产找回密码的短信/邮件投递、承运商实时轨迹尚需外部服务。上线前补充部署容量、限流与监控配置并重新压测。历史阶段的计划、任务清单和验收数据保留用于追溯，当前功能和配置以本交接与 README 为准。
