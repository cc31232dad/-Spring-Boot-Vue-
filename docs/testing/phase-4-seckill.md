# Phase 4 Redis seckill acceptance

## Automated verification

- `backend`: `mvn -Dtest=SeckillSchemaTest,SeckillRedisReservationTest test` passed.
- `frontend`: `npm run test -- --run` passed, 5 files and 11 tests.
- `frontend`: `npm run build` passed.
- Full backend verification should be run with Docker Redis available: `mvn clean verify`.

## 1000-concurrency verification

The repeatable k6 scenario is `tests/load/seckill-1000.js`. Run it only against the isolated `test` profile:

```powershell
$env:BASE_URL = "http://localhost:8080"
$env:ACTIVITY_ID = "<published-activity-id>"
$env:JWT_TOKENS = "<token-1>,<token-2>,..."
k6 run tests/load/seckill-1000.js
```

Set `VUS` and `DURATION` to change the load. The default is 1000 virtual users for 30 seconds, with P95 below 500 ms, P99 below 1000 ms and an error rate below 1% as the acceptance thresholds. After the run, compare successful orders, Redis buyer members, remaining Redis stock and product stock; successful reservations must not exceed activity stock.

## API acceptance

1. Create a product with stock, then create a future seckill activity as an admin.
2. Publish the activity and verify `seckill:stock:{activityId}` is warmed in Redis.
3. Browse `GET /api/seckill` without authentication.
4. Rush with two users and verify each activity stock reservation is atomic.
5. Repeat with the same user and verify the duplicate-purchase error.
6. Force a database insert failure and verify Redis stock and buyer membership are compensated.
7. Cancel a pending seckill order and verify the reservation is restored.
8. Leave a pending order for 15 minutes and verify the scheduled job cancels it and restores Redis state.

## Known environment requirement

The local Docker daemon was unavailable during this verification, so a real Redis concurrency test remains a deployment-environment check.
