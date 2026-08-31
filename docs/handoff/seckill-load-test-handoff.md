# 秒杀压测暂停交接

日期：2026-08-31

## 当前结论

1000 并发压测尚未执行，当前没有可作为验收结果的吞吐量、P95、P99、错误率或库存对账数据。后端已恢复使用 `dev` 环境，启动日志确认连接 `jdbc:mysql://localhost:3306/agromall`；后续压测只能在隔离的 `test` 环境中继续。

当前分支为本地 `main`，最近平台功能提交为 `ef3e3a3`。本地提交尚未推送到远程。

## 已完成

- 已安装 k6：`C:\Program Files\k6\k6.exe`，版本 `v2.2.0`。
- 已创建独立测试数据库 `agromall_test`，项目数据库用户可以访问。
- Redis 容器 `agricultural-mall-redis-1` 已启动并通过健康检查。
- 已使用 `test` profile 启动后端，`GET /api/seckill` 返回成功。
- 前端曾在 `http://localhost:5173/` 启动并可访问。
- `agromall_test` 当前有 2 个账号：1 个 `ADMIN`、1 个 `FARMER`。
- `agromall_test` 当前有 1 个商品、0 个秒杀活动、0 个秒杀订单。
- 已有 k6 脚本：`tests/load/seckill-1000.js`，买家准备脚本：`tests/load/prepare-buyers.ps1`，取消场景：`tests/load/seckill-cancel.js`。

## 未完成

- 没有批量创建 1000 个独立买家账号，也没有生成对应 JWT。
- 没有创建并发布压测专用秒杀活动。
- 没有执行 10、50、100 并发基线。
- 没有执行 1000 并发测试。
- 没有核对成功订单数、商品库存、Redis 库存和买家集合。
- 没有采集最终吞吐量、P95、P99、错误率及 MySQL、Redis 资源指标。

## 脚本调整

`tests/load/seckill-1000.js` 使用 `shared-iterations`，从 `TOKEN_FILE` 读取 Token，每个买家只发送一次请求；默认阈值为 P95 < 500ms、P99 < 1000ms、意外失败率 < 1%。

恢复压测前需要：

1. 运行 `prepare-buyers.ps1` 生成 `tests/load/output/buyer-tokens.json`。
2. 使用 `TOKEN_FILE`、`BASE_URL`、`ACTIVITY_ID` 运行主场景。
3. 区分 HTTP 传输失败与库存售罄、一人一单等预期业务结果。

## 恢复步骤

1. 确认当前业务开发已完成并通过相关测试。
2. 启动 MySQL、Redis，并将后端切换到 `test` profile：

   ```powershell
   cd C:\Users\chen\Documents\Codex\2026-07-19\xain\agricultural-mall\backend
   mvn spring-boot:run "-Dspring-boot.run.profiles=test"
   ```

3. 确认后端连接 `agromall_test`，Redis key 前缀为 `agromall:test:`。
4. 保留现有管理员、农户和商品；检查商品状态、秒杀模式和可用库存。
5. 使用准备脚本创建 1000 个 `USER` 买家并生成 Token 文件：`.\tests\load\prepare-buyers.ps1 -BaseUrl http://localhost:8080 -Count 1000`。
6. 创建并发布测试活动，确认 Redis 已预热活动库存。
7. 依次运行 10、50、100 并发基线，再运行 1000 并发。
8. 对账数据库订单、秒杀订单、商品库存、Redis 库存和买家集合。
9. 记录 k6 汇总和服务资源指标，只有对账一致且阈值通过后才能标记验收完成。

## 环境边界

- `dev`：正常开发数据库，由 `.env` 中 `AGROMALL_DB_URL` 指定；Redis 前缀 `agromall:dev:`。
- `test`：数据库 `agromall_test`；Redis 前缀 `agromall:test:`。
- 切换环境不会删除 `agromall_test` 中现有账号和商品。
- 禁止在 `dev` 或生产环境执行并发压测。
- 主场景示例：`$env:BASE_URL='http://localhost:8080'; $env:ACTIVITY_ID='123'; $env:TOKEN_FILE='tests/load/output/buyer-tokens.json'; k6 run tests/load/seckill-1000.js`。
