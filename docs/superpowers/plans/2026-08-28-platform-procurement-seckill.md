# 平台采购与自营秒杀实施计划

## 2026-10-09 实际进度

当前基线为 `main` / `3e0ca7c`，本轮实现保留在未提交工作区，未推送，远程引用未刷新。原计划下方勾选框记录设计时的步骤，不用当前测试成功推断历史 RED 或提交步骤已执行；最新验收以[本轮任务清单](../../handoff/2026-10-09-unfinished-tasks.md)为准。

| 原计划 | 本轮映射 | 实际证据与剩余条件 |
| --- | --- | --- |
| Task 1 数据模型 | T01/T04/T06/T07 | 测试数据库已迁移 V9—V11，后端全量 147 项通过 |
| Task 2—4 资金、采购、入库 | T02—T04 | 后端闭环与回归已实现；浏览器采购 `91` 已入库 100 件至平台商品 `357`，资金 1000→700，冻结 0；退回及其他边界按最新任务清单验收 |
| Task 5—6 秒杀、取消、发货 | T05—T07 | 后端活动/库存/订单回归通过；浏览器活动 `149` 发布 10 件后剩余 9 件，订单 `195` 已取消且重复抢购被拒，`196` 已发货并确认收货为 `COMPLETED`；退回、更多异常和移动端仍待验收 |
| Task 7—9 前端接口与页面 | T02—T08 | 页面内确认、倒计时、中文错误映射和平台卖家展示已接入；最终 26 个文件、91 项测试和构建通过 |
| Task 10 全量验证、交接、压测 | T09—T12 | 后端 147 项、前端 91 项通过并构建；12 步核心浏览器链路完成，退回/异常/移动端复验仍待补；T12 压测暂停，四档并发均未运行 |

浏览器阶段证据：源商品 `187` 库存 2000→1900，平台商品 `357` 入库 100，活动 `149` 发布 10 后可用库存 90。完整记录见[当前交接](../../handoff/current-project-handoff.md)、[验收说明](../../testing/phase-4-seckill.md)及[压测交接](../../handoff/seckill-load-test-handoff.md)。

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 完成平台采购农户商品、中心仓验收入库、平台自营秒杀、直接生成待发货订单、平台发货和买家取消恢复的闭环。

**Architecture:** 保留农户普通商品和普通订单链路，在模块化单体内新增 `platform` 业务模块统一管理平台主体、资金、采购和中心仓库存。平台商品继续复用 `product` 展示信息，但权威库存只保存在 `platform_inventory`；秒杀模块只消费平台库存，订单通过卖家类型区分农户订单与平台订单。

**Tech Stack:** Java 21、Spring Boot 3.5、Spring Security、MyBatis Plus、Flyway、MySQL 8、Redis Lua、Vue 3、TypeScript、Pinia、Vite、Vitest、k6。

## Global Constraints

- 本期只实现核心秒杀，不开发通用促销、优惠券、真实支付、多仓库、部分验收或复杂财务审批。
- `ADMIN` 代表固定平台主体操作资金、采购、中心仓、秒杀活动和平台订单发货。
- 未登录用户可以浏览商城、商品和秒杀专区；抢购、购物车、收藏、下单和订单操作必须登录。
- 农户普通商品继续使用 `product.stock`；平台商品权威库存只使用 `platform_inventory`。
- 秒杀成功直接生成 `PENDING_SHIPMENT`，不创建支付单，不运行秒杀未支付超时取消。
- 买家发货前可以取消；取消后恢复库存，但买家不能再次参与同一活动。
- 所有资金、采购、库存和订单状态转换使用条件更新并写流水，重复请求不得重复生效。
- 不新增前端大型组件库，页面沿用现有管理后台、农户工作台和商城视觉语言。
- 所有面向用户的新增文案和业务错误信息使用简体中文。

---

## 文件结构

新增后端模块：

```text
backend/src/main/java/com/agromall/platform/
├── api/                 平台资金、采购、库存和平台订单 HTTP 接口及 DTO
├── application/         FundService、ProcurementService、PlatformInventoryService
├── domain/              平台主体、资金、采购、库存、流水及状态对象
└── infrastructure/      MyBatis Mapper 和条件更新 SQL
```

前端新增：

```text
frontend/src/
├── api/platform.ts
├── views/admin/
│   ├── AdminPlatformFundsView.vue
│   ├── AdminProcurementsView.vue
│   ├── AdminPlatformInventoryView.vue
│   ├── AdminSeckillView.vue
│   └── AdminPlatformOrdersView.vue
└── views/farmer/FarmerProcurementsView.vue
```

依赖顺序：数据库模型 → 资金 → 采购锁定 → 验收入库 → 秒杀库存 → 平台订单 → 前端 API/路由 → 三端页面 → 压测。

### Task 1: 建立平台经营、采购、库存和卖家归属数据模型

**Files:**
- Create: `backend/src/main/resources/db/migration/V9__platform_procurement_seckill.sql`
- Create: `backend/src/main/java/com/agromall/platform/domain/PlatformBusiness.java`
- Create: `backend/src/main/java/com/agromall/platform/domain/PlatformWarehouse.java`
- Create: `backend/src/main/java/com/agromall/platform/domain/PlatformFundAccount.java`
- Create: `backend/src/main/java/com/agromall/platform/domain/PlatformFundLedger.java`
- Create: `backend/src/main/java/com/agromall/platform/domain/PlatformProcurement.java`
- Create: `backend/src/main/java/com/agromall/platform/domain/ProcurementStatus.java`
- Create: `backend/src/main/java/com/agromall/platform/domain/PlatformInventory.java`
- Create: `backend/src/main/java/com/agromall/platform/domain/PlatformStockLedger.java`
- Create: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformBusinessMapper.java`
- Create: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformFundAccountMapper.java`
- Create: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformFundLedgerMapper.java`
- Create: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformProcurementMapper.java`
- Create: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformInventoryMapper.java`
- Create: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformStockLedgerMapper.java`
- Modify: `backend/src/main/java/com/agromall/product/domain/Product.java`
- Modify: `backend/src/main/java/com/agromall/order/domain/Order.java`
- Modify: `backend/src/main/java/com/agromall/seckill/domain/SeckillActivity.java`
- Test: `backend/src/test/java/com/agromall/platform/PlatformSchemaTest.java`

**Interfaces:**
- Produces: `ProcurementStatus`, platform domain entities, mapper CRUD interfaces, `Product.ownerType/saleMode/platformBusinessId/sourceProductId`, `Order.sellerType/platformBusinessId`, `SeckillActivity.platformBusinessId`.
- Consumes: existing `users`, `product`, `orders`, `seckill_activity` and Flyway V1-V8 schema.

- [ ] **Step 1: Write the failing migration test**

```java
@SpringBootTest
@Transactional
class PlatformSchemaTest {
    @Autowired JdbcTemplate jdbc;

    @Test
    void seedsPlatformAndBackfillsExistingRows() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM platform_business WHERE id=1", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM platform_warehouse WHERE id=1", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT balance FROM platform_fund_account WHERE platform_business_id=1", BigDecimal.class))
                .isEqualByComparingTo("0.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product WHERE owner_type IS NULL OR sale_mode IS NULL", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE seller_type IS NULL", Integer.class)).isZero();
    }
}
```

- [ ] **Step 2: Run the test and confirm the schema is missing**

Run: `mvn -f backend/pom.xml -Dtest=PlatformSchemaTest test`

Expected: FAIL because `platform_business` does not exist.

- [ ] **Step 3: Add Flyway V9 migration**

Create tables `platform_business`, `platform_warehouse`, `platform_fund_account`, `platform_fund_ledger`, `platform_procurement`, `platform_inventory`, `platform_stock_ledger`; seed business ID `1`, warehouse ID `1`, and zero-balance account. Add these columns and backfills:

```sql
ALTER TABLE product
    MODIFY farmer_id BIGINT NULL,
    ADD owner_type VARCHAR(16) NOT NULL DEFAULT 'FARMER',
    ADD sale_mode VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    ADD platform_business_id BIGINT NULL,
    ADD source_product_id BIGINT NULL;

ALTER TABLE orders
    MODIFY farmer_id BIGINT NULL,
    ADD seller_type VARCHAR(16) NOT NULL DEFAULT 'FARMER',
    ADD platform_business_id BIGINT NULL;

UPDATE seckill_activity SET status='ENDED' WHERE farmer_id IS NOT NULL AND status IN ('DRAFT','PUBLISHED');
ALTER TABLE seckill_activity
    MODIFY farmer_id BIGINT NULL,
    ADD platform_business_id BIGINT NULL;
```

Use `DECIMAL(14,2)` for funds, non-negative checks for every stock/money column, unique `platform_inventory(platform_product_id)`, and unique `product(platform_business_id, source_product_id, sale_mode)`.

- [ ] **Step 4: Add domain entities and mapper interfaces**

Define exact statuses:

```java
public enum ProcurementStatus {
    PENDING_FARMER, ACCEPTED, IN_TRANSIT, RECEIVED, REJECTED, RETURNING, CANCELLED
}
```

Map all new columns with MyBatis Plus. Add `Product.createPlatformSeckill(Product source, Long platformBusinessId)` and `Order.createPlatformSeckill(...)`; neither factory may accept a farmer ID.

- [ ] **Step 5: Run schema and existing schema tests**

Run: `mvn -f backend/pom.xml -Dtest=PlatformSchemaTest,ProductSchemaTest,OrderSchemaTest,SeckillSchemaTest test`

Expected: PASS, with old products backfilled as `FARMER/NORMAL` and old orders as `FARMER`.

- [ ] **Step 6: Commit**

```powershell
git add backend/src/main/resources/db/migration/V9__platform_procurement_seckill.sql backend/src/main/java/com/agromall/platform backend/src/main/java/com/agromall/product/domain/Product.java backend/src/main/java/com/agromall/order/domain/Order.java backend/src/main/java/com/agromall/seckill/domain/SeckillActivity.java backend/src/test/java/com/agromall/platform/PlatformSchemaTest.java
git commit -m "feat: add platform procurement schema"
```

### Task 2: 实现平台采购资金账户和不可变流水

**Files:**
- Create: `backend/src/main/java/com/agromall/platform/api/FundAccountView.java`
- Create: `backend/src/main/java/com/agromall/platform/api/FundLedgerView.java`
- Create: `backend/src/main/java/com/agromall/platform/api/FundTopUpRequest.java`
- Create: `backend/src/main/java/com/agromall/platform/api/AdminPlatformFundController.java`
- Create: `backend/src/main/java/com/agromall/platform/application/PlatformFundService.java`
- Modify: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformFundAccountMapper.java`
- Modify: `backend/src/main/java/com/agromall/common/exception/ErrorCode.java`
- Modify: `backend/src/main/java/com/agromall/common/exception/GlobalExceptionHandler.java`
- Test: `backend/src/test/java/com/agromall/platform/PlatformFundApiTest.java`

**Interfaces:**
- Produces: `FundAccountView getAccount()`, `List<FundLedgerView> listLedger()`, `FundAccountView topUp(Long adminId, FundTopUpRequest request)`, package-level `freeze`, `settle`, `release` used by Task 3/4.
- Consumes: platform account ID `1` and mapper entities from Task 1.

- [ ] **Step 1: Write failing API and concurrency tests**

```java
@Test
void adminTopUpCreatesLedgerAndAvailableBalance() throws Exception {
    mvc.perform(post("/api/admin/platform/funds/top-ups")
            .header("Authorization", bearer(adminToken))
            .contentType(APPLICATION_JSON)
            .content("""{"amount":100000.00,"source":"项目测试资金","reason":"秒杀采购"}"""))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.balance").value(100000.00))
        .andExpect(jsonPath("$.data.frozenAmount").value(0));
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM platform_fund_ledger WHERE type='TOP_UP'", Integer.class)).isOne();
}
```

Also assert `USER`/`FARMER` receive 403, zero/negative top-ups receive 400, and two concurrent freezes cannot make available funds negative.

- [ ] **Step 2: Run focused test**

Run: `mvn -f backend/pom.xml -Dtest=PlatformFundApiTest test`

Expected: FAIL because the controller and service do not exist.

- [ ] **Step 3: Implement conditional fund mutations**

Add mapper operations with these semantics:

```java
int topUp(long accountId, BigDecimal amount); // balance += amount
int freeze(long accountId, BigDecimal amount); // frozen += amount where balance-frozen >= amount
int release(long accountId, BigDecimal amount); // frozen -= amount where frozen >= amount
int settle(long accountId, BigDecimal amount); // balance -= amount, frozen -= amount where both >= amount
```

Every successful mutation inserts exactly one ledger row with `type`, `amount`, `balanceAfter`, `frozenAfter`, `referenceType`, `referenceId`, `operatorId`, `source`, and `reason` in the same transaction.

- [ ] **Step 4: Add API and stable errors**

Add `PLATFORM_FUNDS_INSUFFICIENT`, `PLATFORM_FUND_OPERATION_INVALID`, and Chinese API-facing messages. Expose:

```text
GET  /api/admin/platform/funds
GET  /api/admin/platform/funds/ledger
POST /api/admin/platform/funds/top-ups
```

- [ ] **Step 5: Verify fund behavior**

Run: `mvn -f backend/pom.xml -Dtest=PlatformFundApiTest,GlobalExceptionHandlerTest test`

Expected: PASS; no balance or frozen amount becomes negative.

- [ ] **Step 6: Commit**

```powershell
git add backend/src/main/java/com/agromall/platform backend/src/main/java/com/agromall/common backend/src/test/java/com/agromall/platform/PlatformFundApiTest.java
git commit -m "feat: add platform procurement funds"
```

### Task 3: 实现采购报价、农户确认和在途状态

**Files:**
- Create: `backend/src/main/java/com/agromall/platform/api/CreateProcurementRequest.java`
- Create: `backend/src/main/java/com/agromall/platform/api/RejectProcurementRequest.java`
- Create: `backend/src/main/java/com/agromall/platform/api/ShipProcurementRequest.java`
- Create: `backend/src/main/java/com/agromall/platform/api/ProcurementView.java`
- Create: `backend/src/main/java/com/agromall/platform/api/AdminProcurementController.java`
- Create: `backend/src/main/java/com/agromall/platform/api/FarmerProcurementController.java`
- Create: `backend/src/main/java/com/agromall/platform/application/ProcurementService.java`
- Modify: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformProcurementMapper.java`
- Modify: `backend/src/main/java/com/agromall/product/infrastructure/ProductMapper.java`
- Modify: `backend/src/main/java/com/agromall/common/exception/ErrorCode.java`
- Modify: `backend/src/main/java/com/agromall/common/exception/GlobalExceptionHandler.java`
- Test: `backend/src/test/java/com/agromall/platform/ProcurementApiTest.java`

**Interfaces:**
- Produces: `create`, `accept`, `reject`, `ship`, `cancelBeforeShipment`, `startReturn`, `confirmReturn`, and role-scoped list methods.
- Consumes: `PlatformFundService.freeze/release`, farmer product stock, `ProcurementStatus`.

- [ ] **Step 1: Write failing lifecycle tests**

```java
@Test
void farmerAcceptAtomicallyDeductsStockAndFreezesFunds() throws Exception {
    long procurementId = createProcurement(productId, 30, "8.00");
    mvc.perform(patch("/api/farmer/procurements/{id}/accept", procurementId)
            .header("Authorization", bearer(farmerToken)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("ACCEPTED"));
    assertThat(productMapper.selectById(productId).getStock()).isEqualTo(70);
    assertThat(fundAccount().getFrozenAmount()).isEqualByComparingTo("240.00");
}
```

Add tests for insufficient farmer stock, insufficient funds, wrong farmer, duplicate accept, reject before acceptance, cancel after acceptance restoring stock/funds, ship changing `ACCEPTED -> IN_TRANSIT`, and return confirmation restoring both resources.

- [ ] **Step 2: Run focused test**

Run: `mvn -f backend/pom.xml -Dtest=ProcurementApiTest test`

Expected: FAIL because procurement endpoints do not exist.

- [ ] **Step 3: Implement conditional stock and status transitions**

Add exact mapper contracts:

```java
int deductFarmerStock(Long productId, Long farmerId, int quantity); // owner=FARMER,status=ON_SALE,stock>=quantity
int restoreFarmerStock(Long productId, Long farmerId, int quantity);
int transition(Long id, Long farmerId, ProcurementStatus from, ProcurementStatus to);
```

In `accept`, perform conditional stock deduction, fund freeze, `PENDING_FARMER -> ACCEPTED`, and ledger insert within one `@Transactional` method. Roll back all changes when any conditional update returns `0`.

- [ ] **Step 4: Expose role-scoped APIs**

Implement the admin and farmer endpoints from the approved spec. `ship` accepts `carrierName` and `trackingNo`; only the owning farmer can mutate a procurement assigned to them.

- [ ] **Step 5: Verify lifecycle and permissions**

Run: `mvn -f backend/pom.xml -Dtest=ProcurementApiTest,AuthorizationApiTest test`

Expected: PASS; duplicate requests have no second financial or stock effect.

- [ ] **Step 6: Commit**

```powershell
git add backend/src/main/java/com/agromall/platform backend/src/main/java/com/agromall/product/infrastructure/ProductMapper.java backend/src/main/java/com/agromall/common backend/src/test/java/com/agromall/platform/ProcurementApiTest.java
git commit -m "feat: add platform procurement workflow"
```

### Task 4: 实现中心仓验收入库和平台秒杀商品

**Files:**
- Create: `backend/src/main/java/com/agromall/platform/api/PlatformInventoryView.java`
- Create: `backend/src/main/java/com/agromall/platform/api/StockLedgerView.java`
- Create: `backend/src/main/java/com/agromall/platform/api/AdminPlatformInventoryController.java`
- Create: `backend/src/main/java/com/agromall/platform/application/PlatformInventoryService.java`
- Modify: `backend/src/main/java/com/agromall/platform/application/ProcurementService.java`
- Modify: `backend/src/main/java/com/agromall/platform/infrastructure/PlatformInventoryMapper.java`
- Modify: `backend/src/main/java/com/agromall/product/infrastructure/ProductMapper.java`
- Test: `backend/src/test/java/com/agromall/platform/ProcurementReceivingTest.java`

**Interfaces:**
- Produces: `receive(Long adminId, Long procurementId)`, `rejectReceipt(...)`, `reserveForActivity`, `lockForOrder`, `restoreCancelledOrder`, `shipOrder`, `releaseActivity`.
- Consumes: received procurement, platform product factory, `PlatformFundService.settle`, inventory and stock ledger mappers.

- [ ] **Step 1: Write failing receiving and idempotency tests**

```java
@Test
void receiveCreatesPlatformProductInventoryAndSettlesFundsOnce() {
    ProcurementView received = service.receive(adminId, inTransitProcurementId);
    Product platformProduct = productMapper.selectById(received.platformProductId());
    assertThat(platformProduct.getOwnerType()).isEqualTo("PLATFORM");
    assertThat(platformProduct.getSaleMode()).isEqualTo("SECKILL_ONLY");
    assertThat(inventoryMapper.selectByProductId(platformProduct.getId()).getAvailableStock()).isEqualTo(30);
    assertThat(fundAccount().getFrozenAmount()).isZero();
    assertThatThrownBy(() -> service.receive(adminId, inTransitProcurementId))
            .isInstanceOf(BusinessException.class);
}
```

Also test a second received procurement for the same source product increments the existing inventory instead of creating a duplicate platform product.

- [ ] **Step 2: Run focused test**

Run: `mvn -f backend/pom.xml -Dtest=ProcurementReceivingTest test`

Expected: FAIL because receiving and inventory services are missing.

- [ ] **Step 3: Implement receive transaction**

Within one transaction: conditionally transition `IN_TRANSIT -> RECEIVED`, find-or-create platform product by `(platform_business_id, source_product_id, SECKILL_ONLY)`, upsert `available_stock += quantity`, insert `PROCUREMENT_RECEIPT` stock ledger, settle frozen funds, and store `platformProductId` on the procurement.

- [ ] **Step 4: Implement inventory conditional operations**

Use atomic SQL contracts:

```java
int reserveForActivity(Long productId, int quantity); // available -= q, activityReserved += q
int lockForOrder(Long productId, int quantity);       // activityReserved -= q, orderLocked += q
int restoreToActivity(Long productId, int quantity);  // orderLocked -= q, activityReserved += q
int restoreToAvailable(Long productId, int quantity); // orderLocked -= q, available += q
int releaseActivity(Long productId, int quantity);    // activityReserved -= q, available += q
int ship(Long productId, int quantity);               // orderLocked -= q
```

- [ ] **Step 5: Verify receiving and inventory APIs**

Run: `mvn -f backend/pom.xml -Dtest=ProcurementReceivingTest,PlatformSchemaTest test`

Expected: PASS; platform `product.stock` remains unused and platform inventory never becomes negative.

- [ ] **Step 6: Commit**

```powershell
git add backend/src/main/java/com/agromall/platform backend/src/main/java/com/agromall/product backend/src/test/java/com/agromall/platform/ProcurementReceivingTest.java
git commit -m "feat: add platform warehouse receiving"
```

### Task 5: 将秒杀改为平台库存和直接待发货订单

**Files:**
- Modify: `backend/src/main/java/com/agromall/seckill/application/SeckillService.java`
- Modify: `backend/src/main/java/com/agromall/seckill/api/SeckillActivityView.java`
- Modify: `backend/src/main/java/com/agromall/seckill/api/CreateSeckillActivityRequest.java`
- Modify: `backend/src/main/java/com/agromall/seckill/api/AdminSeckillController.java`
- Modify: `backend/src/main/java/com/agromall/seckill/api/SeckillController.java`
- Modify: `backend/src/main/java/com/agromall/seckill/domain/SeckillActivityStatus.java`
- Modify: `backend/src/main/java/com/agromall/seckill/infrastructure/SeckillActivityMapper.java`
- Modify: `backend/src/main/java/com/agromall/order/domain/Order.java`
- Delete: `backend/src/main/java/com/agromall/seckill/application/SeckillTimeoutJob.java`
- Modify: `backend/src/main/java/com/agromall/seckill/infrastructure/SeckillOrderMapper.java`
- Test: `backend/src/test/java/com/agromall/seckill/PlatformSeckillFlowTest.java`
- Test: `backend/src/test/java/com/agromall/seckill/SeckillRedisReservationTest.java`

**Interfaces:**
- Produces: platform-only activity create/publish/end/cancel/list/rush and `PENDING_SHIPMENT` platform orders.
- Consumes: `PlatformInventoryService`, Redis reservation/compensation, platform product metadata.

- [ ] **Step 1: Write failing platform seckill tests**

Cover these assertions:

```java
assertThat(service.rush(activityId, buyerId, request).status()).isEqualTo("PENDING_SHIPMENT");
assertThat(order.getSellerType()).isEqualTo("PLATFORM");
assertThat(order.getFarmerId()).isNull();
assertThat(paymentMapper.selectList(null)).isEmpty();
assertThat(inventory.getActivityReservedStock()).isEqualTo(initialReserved - 1);
assertThat(inventory.getOrderLockedStock()).isEqualTo(1);
```

Also test: farmer product cannot create an activity, publish reserves inventory once, duplicate publish is rejected, Redis/DB failure compensates, listing includes upcoming/running/sold-out but excludes ended/cancelled, and only one unfinished activity exists per platform product.

- [ ] **Step 2: Run focused test**

Run: `mvn -f backend/pom.xml -Dtest=PlatformSeckillFlowTest,SeckillRedisReservationTest test`

Expected: FAIL because current flow deducts `product.stock` and creates `PENDING_PAYMENT` farmer orders.

- [ ] **Step 3: Refactor activity lifecycle**

Add `CANCELLED`. Create drafts only for `PLATFORM/SECKILL_ONLY` products. Publishing reserves platform inventory before Redis warmup; if Redis warmup fails, release the inventory in a compensating transaction and keep the activity unpublished. Ending/cancelling returns only unsold activity inventory.

Add `SeckillRedisReservation.closeActivity(Long activityId)` to delete the activity stock key after the database has returned unsold inventory. Keep the buyers key until its configured expiry so a cancelled buyer cannot re-enter a recently closed activity.

- [ ] **Step 4: Refactor rush transaction**

After Redis reserve: conditionally move one unit `activity_reserved -> order_locked`, create `Order.createPlatformSeckill(...)` with status `PENDING_SHIPMENT`, create item and `seckill_orders`. On any database exception, roll back DB state and call Redis compensation once.

- [ ] **Step 5: Remove payment timeout behavior from seckill**

Delete the scheduled job and expired-payment query. Keep the generic payment module for normal orders, but reject payment creation for platform `SECKILL` orders because they are never `PENDING_PAYMENT`.

- [ ] **Step 6: Verify the seckill backend**

Run: `mvn -f backend/pom.xml -Dtest=PlatformSeckillFlowTest,SeckillRedisReservationTest,PaymentServiceTest test`

Expected: PASS; successful rushes are stable `PENDING_SHIPMENT` orders.

- [ ] **Step 7: Commit**

```powershell
git add backend/src/main/java/com/agromall/seckill backend/src/main/java/com/agromall/order/domain/Order.java backend/src/test/java/com/agromall/seckill
git commit -m "feat: use platform inventory for seckill"
```

### Task 6: 实现买家取消恢复和平台订单发货

**Files:**
- Create: `backend/src/main/java/com/agromall/platform/api/AdminPlatformOrderController.java`
- Create: `backend/src/main/java/com/agromall/platform/application/PlatformOrderService.java`
- Modify: `backend/src/main/java/com/agromall/order/application/OrderService.java`
- Modify: `backend/src/main/java/com/agromall/order/api/OrderView.java`
- Modify: `backend/src/main/java/com/agromall/order/infrastructure/OrderMapper.java`
- Modify: `backend/src/main/java/com/agromall/seckill/application/SeckillRedisReservation.java`
- Test: `backend/src/test/java/com/agromall/platform/PlatformOrderApiTest.java`

**Interfaces:**
- Produces: `GET /api/admin/platform/orders`, `PATCH /api/admin/platform/orders/{id}/ship`; generic buyer cancel supports platform orders.
- Consumes: `PlatformInventoryService`, activity timing, seckill order lookup, existing `/api/orders/{id}/cancel`.

- [ ] **Step 1: Write failing cancel and ship tests**

```java
@Test
void buyerCancelsPendingPlatformOrderAndCannotRushAgain() throws Exception {
    mvc.perform(patch("/api/orders/{id}/cancel", orderId).header("Authorization", bearer(buyerToken)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    assertThat(inventory.getOrderLockedStock()).isZero();
    assertThat(redis.opsForSet().isMember(buyersKey, buyerId.toString())).isTrue();
}
```

Add tests for active activity restoring Redis/activity inventory, ended activity restoring available inventory, duplicate cancel idempotency rejection, non-owner cancel, admin-only platform shipping, and farmer inability to see or ship platform orders.

- [ ] **Step 2: Run focused test**

Run: `mvn -f backend/pom.xml -Dtest=PlatformOrderApiTest test`

Expected: FAIL because generic cancel restores farmer stock and platform shipping does not exist.

- [ ] **Step 3: Implement seller-aware order operations**

Branch `OrderService.cancel` by `sellerType`. For platform orders, conditionally change `PENDING_SHIPMENT -> CANCELLED`, then restore inventory according to activity time without removing the Redis buyer membership. For farmer orders, preserve existing stock restoration behavior.

Add this Redis contract instead of reusing database-failure compensation:

```java
public void restoreStockKeepingBuyer(Long activityId) {
    redis.opsForValue().increment(stockKey(activityId));
}
```

Call it only when the activity is still `PUBLISHED` and `now < endAt`. `compensate(activityId, buyerId)` remains reserved for failed order creation because that failure must restore both stock and buyer eligibility.

Implement platform shipping as `PENDING_SHIPMENT -> SHIPPED`, decrement `order_locked_stock`, and insert `SALE_SHIPMENT` stock ledger in one transaction.

- [ ] **Step 4: Extend order views**

Return `sellerType`, nullable `farmerId`, nullable `platformBusinessId`, and `sellerName`. Existing frontend consumers must continue receiving all current fields.

- [ ] **Step 5: Verify order permissions and regression**

Run: `mvn -f backend/pom.xml -Dtest=PlatformOrderApiTest,OrderPermissionApiTest,OrderFlowIntegrationTest test`

Expected: PASS; farmer order behavior is unchanged and platform orders are admin-shipped.

- [ ] **Step 6: Commit**

```powershell
git add backend/src/main/java/com/agromall/platform backend/src/main/java/com/agromall/order backend/src/main/java/com/agromall/seckill/application/SeckillRedisReservation.java backend/src/test/java/com/agromall/platform/PlatformOrderApiTest.java
git commit -m "feat: add platform seckill fulfillment"
```

### Task 7: 增加前端平台 API、类型、路由和角色导航

**Files:**
- Create: `frontend/src/api/platform.ts`
- Create: `frontend/src/api/platform.spec.ts`
- Modify: `frontend/src/api/orders.ts`
- Modify: `frontend/src/api/seckill.ts`
- Modify: `frontend/src/router/index.ts`
- Modify: `frontend/src/router/roleWorkspaces.spec.ts`
- Modify: `frontend/src/views/admin/AdminLayout.vue`
- Modify: `frontend/src/views/farmer/FarmerLayout.vue`

**Interfaces:**
- Produces: typed platform fund/procurement/inventory/admin-seckill/platform-order API functions and named routes consumed by Tasks 8-9.
- Consumes: backend endpoints from Tasks 2-6.

- [ ] **Step 1: Write failing API contract and route tests**

```ts
it('accepts the farmer procurement through the scoped endpoint', async () => {
  vi.mocked(http.patch).mockResolvedValue({ data: { data: { id: 7, status: 'ACCEPTED' } } })
  await acceptProcurement(7)
  expect(http.patch).toHaveBeenCalledWith('/farmer/procurements/7/accept')
})

it('keeps platform administration under ADMIN routes', () => {
  expect(source).toContain("name: 'admin-procurements'")
  expect(source).toContain("name: 'admin-platform-orders'")
})
```

- [ ] **Step 2: Run focused frontend tests**

Run: `npm --prefix frontend run test -- --run src/api/platform.spec.ts src/router/roleWorkspaces.spec.ts`

Expected: FAIL because API functions and routes are missing.

- [ ] **Step 3: Implement exact frontend types and API functions**

Define `ProcurementStatus`, `Procurement`, `FundAccount`, `FundLedger`, `PlatformInventory`, `StockLedger`, extended `SeckillActivity`, and extended `Order` with nullable farmer/platform fields. Do not use `any`.

- [ ] **Step 4: Add routes and icon navigation**

Add admin routes `/admin/funds`, `/admin/procurements`, `/admin/inventory`, `/admin/seckill`, `/admin/platform-orders`; add farmer route `/farmer/procurements`. Use existing `@lucide/vue` icons and update title maps.

- [ ] **Step 5: Verify API and route contracts**

Run: `npm --prefix frontend run test -- --run src/api/platform.spec.ts src/router/roleWorkspaces.spec.ts`

Expected: PASS.

- [ ] **Step 6: Commit**

```powershell
git add frontend/src/api frontend/src/router frontend/src/views/admin/AdminLayout.vue frontend/src/views/farmer/FarmerLayout.vue
git commit -m "feat: add platform management routes"
```

### Task 8: 构建管理员和农户的采购、资金、库存、活动及订单页面

**Files:**
- Create: `frontend/src/views/admin/AdminPlatformFundsView.vue`
- Create: `frontend/src/views/admin/AdminProcurementsView.vue`
- Create: `frontend/src/views/admin/AdminPlatformInventoryView.vue`
- Create: `frontend/src/views/admin/AdminSeckillView.vue`
- Create: `frontend/src/views/admin/AdminPlatformOrdersView.vue`
- Create: `frontend/src/views/farmer/FarmerProcurementsView.vue`
- Create: `frontend/src/views/admin/platformManagement.spec.ts`
- Create: `frontend/src/views/farmer/FarmerProcurementsView.spec.ts`
- Modify: `frontend/src/styles.css`

**Interfaces:**
- Produces: complete role-specific management surfaces with loading, empty, success, error, disabled, and confirmation states.
- Consumes: typed APIs and routes from Task 7.

- [ ] **Step 1: Write failing component behavior tests**

Assert the administrator can submit a top-up with amount/source/reason, create a procurement from an approved farmer product, receive only `IN_TRANSIT` procurement, publish only valid draft activities, and ship only `PENDING_SHIPMENT` platform orders. Assert the farmer sees only their procurement and actions allowed by status.

```ts
expect(wrapper.text()).toContain('平台采购')
expect(wrapper.get('[data-action="accept"]').attributes('disabled')).toBeUndefined()
expect(wrapper.find('[data-action="ship"]').exists()).toBe(false)
```

- [ ] **Step 2: Run component tests**

Run: `npm --prefix frontend run test -- --run src/views/admin/platformManagement.spec.ts src/views/farmer/FarmerProcurementsView.spec.ts`

Expected: FAIL because the views do not exist.

- [ ] **Step 3: Implement admin pages**

Use unframed workspace sections, compact tables/lists, status chips, explicit totals, and confirmation dialogs for cancellation, rejection, receiving, ending activities, and shipping. Do not nest cards or introduce decorative hero content.

- [ ] **Step 4: Implement farmer procurement page**

Show unit price, quantity, total amount, delivery deadline, status, rejection/return information, and relevant actions. After acceptance, refresh both procurement and farmer product stock so the reduced sellable quantity is visible immediately.

- [ ] **Step 5: Add responsive styles and verify**

Run: `npm --prefix frontend run test -- --run src/views/admin/platformManagement.spec.ts src/views/farmer/FarmerProcurementsView.spec.ts`

Run: `npm --prefix frontend run build`

Expected: tests PASS and production build succeeds.

- [ ] **Step 6: Commit**

```powershell
git add frontend/src/views/admin frontend/src/views/farmer/FarmerProcurementsView.vue frontend/src/views/farmer/FarmerProcurementsView.spec.ts frontend/src/styles.css
git commit -m "feat: add platform procurement workspaces"
```

### Task 9: 完善游客秒杀专区和平台订单买家体验

**Files:**
- Modify: `frontend/src/views/SeckillView.vue`
- Modify: `frontend/src/stores/seckill.ts`
- Modify: `frontend/src/stores/seckill.spec.ts`
- Modify: `frontend/src/views/OrderDetailView.vue`
- Modify: `frontend/src/views/OrderListView.vue`
- Modify: `frontend/src/views/user/UserOrdersView.vue`
- Modify: `frontend/src/views/orderExperience.ts`
- Modify: `frontend/src/views/orderExperience.spec.ts`
- Create: `frontend/src/views/SeckillView.spec.ts`
- Modify: `frontend/src/styles.css`

**Interfaces:**
- Produces: anonymous activity browsing, upcoming/running/sold-out UI, login redirect, direct-success copy, platform seller label, pre-shipment cancellation, and no payment entry for seckill orders.
- Consumes: extended activity/order types and existing generic cancel API.

- [ ] **Step 1: Write failing buyer experience tests**

```ts
expect(activityState(upcoming, now)).toBe('UPCOMING')
expect(activityState(runningSoldOut, now)).toBe('SOLD_OUT')
expect(getOrderExperience('PENDING_SHIPMENT', 'SECKILL')).toEqual({ payment: false, review: false })
```

Mount the view logged out, click rush, and assert navigation to `/login?redirect=/seckill`. Assert successful rush copy is `抢购成功，订单已进入待发货。`, not a payment prompt.

- [ ] **Step 2: Run focused tests**

Run: `npm --prefix frontend run test -- --run src/views/SeckillView.spec.ts src/stores/seckill.spec.ts src/views/orderExperience.spec.ts`

Expected: FAIL on missing product metadata, sold-out state, and direct-purchase behavior.

- [ ] **Step 3: Implement the seckill catalog**

Display actual product image/name/origin, “平台自营”, reference price, seckill price, countdown, limit, and state-specific button. Keep upcoming and sold-out published activities visible; hide ended/cancelled. Preserve anonymous GET access.

- [ ] **Step 4: Implement seller-aware order actions**

Show “平台自营” for platform orders and “农户直供” for farmer orders. Show cancel for `PENDING_SHIPMENT` platform seckill orders, hide payment for every platform seckill order, and retain ordinary order payment behavior where applicable.

- [ ] **Step 5: Verify buyer UI and build**

Run: `npm --prefix frontend run test -- --run src/views/SeckillView.spec.ts src/stores/seckill.spec.ts src/views/orderExperience.spec.ts src/api/orders.spec.ts`

Run: `npm --prefix frontend run build`

Expected: PASS and build succeeds.

- [ ] **Step 6: Commit**

```powershell
git add frontend/src/views frontend/src/stores/seckill.ts frontend/src/stores/seckill.spec.ts frontend/src/styles.css
git commit -m "feat: complete platform seckill buyer flow"
```

### Task 10: 修正压测脚本、完成全量验证和交接

**Files:**
- Modify: `tests/load/seckill-1000.js`
- Create: `tests/load/seckill-cancel.js`
- Create: `tests/load/prepare-buyers.ps1`
- Modify: `.gitignore`
- Modify: `docs/testing/phase-4-seckill.md`
- Modify: `docs/handoff/seckill-load-test-handoff.md`
- Modify: `docs/handoff/current-project-handoff.md`

**Interfaces:**
- Produces: token-file-driven one-request-per-buyer k6 scenario, isolated cancellation scenario, exact reconciliation queries, and current handoff state.
- Consumes: completed backend/frontend APIs and isolated `test` profile.

- [ ] **Step 1: Add a failing static contract check for the load scenario**

Use PowerShell to assert the script contains `shared-iterations`, `iterations: tokens.length`, `maxDuration`, and `SharedArray`, and no longer contains `constant-vus` or `JWT_TOKENS`:

```powershell
$script = Get-Content -Raw tests/load/seckill-1000.js
if ($script -notmatch 'shared-iterations' -or $script -match 'constant-vus|JWT_TOKENS') { exit 1 }
```

Expected before modification: exit code `1`.

- [ ] **Step 2: Implement token preparation and one-shot k6 scenario**

`prepare-buyers.ps1` registers/logs in buyers `loadbuyer0001` through `loadbuyer1000` against `BASE_URL`, writes JSON to a gitignored local output path, and stops on any failed account. `seckill-1000.js` reads that JSON through `SharedArray`; each iteration selects one unique token and sends exactly one rush request.

Add `tests/load/output/` to `.gitignore`; never print or commit JWT values.

Use thresholds:

```js
thresholds: {
  http_req_duration: ['p(95)<500', 'p(99)<1000'],
  unexpected_failures: ['rate<0.01'],
}
```

Count sold-out and duplicate business responses separately from HTTP/transport failures.

- [ ] **Step 3: Add isolated cancellation scenario and reconciliation commands**

`seckill-cancel.js` creates one order, cancels it, then verifies the user cannot rush again. Document SQL/Redis checks for successful orders, `activity_reserved_stock`, `order_locked_stock`, available stock, Redis stock, and buyer membership.

- [ ] **Step 4: Run backend and frontend verification**

Run: `mvn -f backend/pom.xml clean verify`

Expected: all backend tests pass with zero failures and errors.

Run: `npm --prefix frontend run test -- --run`

Expected: all frontend tests pass.

Run: `npm --prefix frontend run build`

Expected: production build succeeds.

- [ ] **Step 5: Run browser acceptance**

With MySQL, Redis, backend and frontend running, verify at `1440x900` and `390x844`:

1. Anonymous user opens home, product detail and `/seckill` without login.
2. Anonymous rush redirects to login and returns to `/seckill` after login.
3. Admin tops up funds and creates a procurement.
4. Farmer accepts; source stock decreases; farmer ships.
5. Admin receives; platform inventory and settled funds update.
6. Admin creates/publishes activity; buyer rush creates a `PENDING_SHIPMENT` platform order without payment UI.
7. Buyer cancels before shipment; stock restores but repeated rush is rejected.
8. A second order can be shipped only by admin and completed by its buyer.

- [ ] **Step 6: Run staged load tests only in the isolated test environment**

Run 10, 50, and 100 buyer baselines before 1000 buyers. Do not cancel or ship during the main run. Record actual throughput, P95, P99, unexpected failure rate, and reconciliation results. Do not claim the 1000-user acceptance passed unless the run and reconciliation both succeed.

- [ ] **Step 7: Final checks and commit**

Run: `git diff --check`

Run: `git status --short`

Expected: only intended files remain changed; no `.env`, token output, uploads, `target`, `dist`, or `node_modules` are staged.

```powershell
git add .gitignore tests/load docs/testing/phase-4-seckill.md docs/handoff/seckill-load-test-handoff.md docs/handoff/current-project-handoff.md
git commit -m "test: verify platform seckill flow"
```
