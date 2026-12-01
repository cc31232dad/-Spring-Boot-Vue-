# 平台采购与秒杀验收

> 2026-12-01：以下步骤和证据保留 2026-10-09 的阶段记录；当前使用 V14 异步秒杀，抢购 HTTP 202 后需查询 `SUCCESS` 才能计入订单成功。最新架构、隔离配置与压测记录见 [README](../../README.md#异步秒杀)，本次全量测试结果见[当前交接](../handoff/current-project-handoff.md)。

更新日期：2026-10-09。任务进度以[本轮任务清单](../handoff/2026-10-09-unfinished-tasks.md)为准。

## 当前证据

| 验证 | 最新结果 | 证据 |
| --- | --- | --- |
| 后端全量测试 | `test` 环境 147 项通过，0 失败、0 错误 | `.superpowers/sdd/backend-full-test-final.log`，2026-10-09 18:25:52 |
| 前端测试与构建 | 26 个测试文件、91 项测试及构建通过；页面内确认、倒计时、中文错误映射和平台卖家展示已复测 | `.superpowers/sdd/frontend-review-report.md` |
| 浏览器采购与入库 | 采购 `91` 已验收 100 件，源商品 `187` 库存 2000→1900，平台商品 `357` 入库 100 件；资金 1000→700，冻结为 0 | `.superpowers/sdd/browser-midpoint-data.txt` |
| 浏览器秒杀与订单 | 活动 `149` 发布后曾为 10 件、剩余 9 件，随后自然结束并回收未售库存；当前平台库存 99/0/0（可用/活动冻结/订单锁定），活动余量 0、Redis 活动键已清理；订单 `195` 已取消且重复抢购被拒，订单 `196` 已发货并确认收货为 `COMPLETED` | `.superpowers/sdd/browser-midpoint-data.txt`；`.superpowers/sdd/browser-core-reconciliation.json`；移动端和退回边界仍待用户验收 |
| 并发压测 | T12 暂停，10、50、100、1000 并发均未运行 | [压测交接](../handoff/seckill-load-test-handoff.md) |

## 环境与命令

本轮使用本机 MySQL `3306`、Redis `6379`。Docker 引擎已恢复，Compose 当前没有运行服务；不要在相同端口重复启动依赖。

后端必须使用 `test` 环境：数据库 `agromall_test`、Redis 前缀 `agromall:test:`、上传目录 `backend/uploads/test-products`。凭据通过本地环境配置提供，不写入验收文档。

```powershell
# 在项目根目录执行，含点的 Maven 参数需要引号
mvn -f backend/pom.xml '-Dspring.profiles.active=test' test
npm --prefix frontend run test -- --run
npm --prefix frontend run build
git diff --check
```

启动后端：

```powershell
cd backend
mvn spring-boot:run '-Dspring-boot.run.profiles=test'
```

启动前端：

```powershell
cd frontend
npm run dev -- --host 0.0.0.0
```

浏览器地址为 `http://localhost:5173/`，后端为 `http://localhost:8080`。代码变更后重启旧后端进程，确认启动日志仍连接 `agromall_test`。

## 浏览器闭环

准备管理员、农户和两个不同买家账号，分别验证 `1440×900` 与 `390×844`。每一步保存相关 ID、状态、接口结果、库存与资金前后数值；截图和日志不包含密码或 JWT。

| 步骤 | 操作 | 必须验证 |
| --- | --- | --- |
| 1 | 管理员登录 `/admin` | 管理入口和角色权限正确 |
| 2 | 在资金页补款 | 总余额、冻结金额、可用金额与资金流水一致 |
| 3 | 选择已审核可销售农户商品并创建采购 | `PENDING_FARMER`；资金与农户库存不变 |
| 4 | 本人农户接受并发货 | 一次扣农户库存、冻结资金；进入 `IN_TRANSIT` |
| 5 | 管理员验收入库 | 生成或复用独立平台商品，入库和结算一次；来源农户库存不再次扣减 |
| 6 | 从平台库存创建活动草稿 | 草稿可见且不占库存，限购为 1 |
| 7 | 发布活动 | 可用库存转入活动冻结库存，数据库活动余量与 Redis 一致 |
| 8 | 游客浏览 `/seckill` | 名称、图片、原价、秒杀价、平台自营、倒计时和余量正确；抢购跳登录并回到原页 |
| 9 | 两个不同买家各抢购一笔 | 均直接生成 `PENDING_SHIPMENT`，没有支付入口 |
| 10 | 第一位买家取消本人未发货订单 | 有效活动恢复活动库存和 Redis；取消后保留资格记录，不能再次抢购 |
| 11 | 管理员发货另一笔订单 | `SHIPPED`，订单锁定库存出库一次；取消订单不能用于该步骤 |
| 12 | 该买家确认收货 | `COMPLETED`，三端状态一致；本轮订单 `196` 已完成 |

补充边界：接受前取消、接受后发货前取消、农户拒绝、发货后拒收进入 `RETURNING`、本人确认退回；资金和库存不足；非法参数、错误角色和非本人资源；重复接受、入库、退回、取消、发布和结束；活动到期、手动结束、取消、售罄和结束后订单取消；图片上传保存刷新及移动端无溢出。

## 库存与资金口径

- 农户普通商品使用 `product.stock`；平台商品必须为 `PLATFORM/SECKILL_ONLY`，权威库存使用 `platform_inventory`。
- 草稿不占库存，发布从 `available_stock` 转入 `activity_reserved_stock`；抢购从活动冻结转入 `order_locked_stock`；发货扣订单锁定库存；活动结束回收未售活动库存到可用库存。
- 活动仍有效时，取消恢复活动冻结库存与 Redis；活动结束或取消后，订单取消恢复平台可用库存。买家参与记录保持不变。
- 活动结束仅回收本活动未售余量，订单锁定库存保留到取消或发货。
- 采购接受冻结资金，验收扣余额并释放对应冻结；取消或确认退回释放冻结。秒杀收入不会自动补充采购资金。

## 压测门槛

T01—T11 的功能、回归、浏览器和交接证据全部通过后，才进入 T12。启动前先修复买家唯一索引、意外失败指标与取消断言，再按 10→50→100→1000 并发顺序执行，每轮通过对账后升级。

P95 < 500 ms、P99 < 1000 ms、意外失败率 < 1% 是目标阈值，当前没有对应实测结果。压测命令、隔离要求与对账步骤见[压测交接](../handoff/seckill-load-test-handoff.md)。
