# Phase 4 Redis seckill acceptance

## Automated verification

- `backend`: 当前全量测试已通过（包含平台采购、库存、订单和秒杀回归）。
- `frontend`: `npm run test -- --run` passed, 23 files and 54 tests.
- `frontend`: `npm run build` passed.
- 秒杀发布失败补偿、活动结束库存回收、平台订单取消测试均已通过。

## 1000-concurrency verification

The repeatable k6 scenario is `tests/load/seckill-1000.js`. Run it only against the isolated `test` profile:

```powershell
$env:BASE_URL = "http://localhost:8080"
$env:ACTIVITY_ID = "<published-activity-id>"
$env:TOKEN_FILE = "tests/load/output/buyer-tokens.json"
k6 run tests/load/seckill-1000.js
```

Set `VUS` and `MAX_DURATION` to change execution limits. The default is 1000 shared iterations, one request per token, with P95 below 500 ms, P99 below 1000 ms and unexpected failures below 1%. After the run, compare successful orders, platform inventory, Redis stock and buyer membership.

## API acceptance

1. Create a product with stock, then create a future seckill activity as an admin.
2. Publish the activity and verify `seckill:stock:{activityId}` is warmed in Redis.
3. Browse `GET /api/seckill` without authentication.
4. Rush with two users and verify each activity stock reservation is atomic.
5. Repeat with the same user and verify the duplicate-purchase error.
6. Force a database insert failure and verify Redis stock and buyer membership are compensated.
7. Cancel a pending seckill order and verify the reservation is restored.
8. Cancel a `PENDING_SHIPMENT` platform order and verify platform inventory is restored while the buyer membership remains.

## Known environment requirement

The local Docker daemon was unavailable during this verification, so a real Redis concurrency test remains a deployment-environment check.
