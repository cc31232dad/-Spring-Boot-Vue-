# 平台采购与自营秒杀设计

日期：2026-08-28

## 目标

建立“平台采购农户商品、中心仓验收入库、平台自营秒杀、平台发货”的完整链路。农户普通商品和平台秒杀商品使用独立库存，平台承担自营商品的定价、仓储、销售和盈亏责任。

本期只实现核心秒杀，不开发通用促销、优惠券、真实支付、多仓库或复杂财务审批。

## 角色与访问

- `ADMIN`：代表平台操作采购资金、采购单、中心仓、秒杀活动和平台订单发货。
- `FARMER`：处理发给自己的采购单，负责确认报价和向中心仓交货。
- `USER`：购买秒杀商品，管理自己的订单。
- 平台主体和中心仓是业务数据，不是登录账号。

未登录用户不需要游客账号。以下页面允许直接访问：

- 商城首页和普通商品详情。
- 秒杀专区 `/seckill` 和秒杀活动详情。
- 登录和注册页面。

未登录用户点击抢购、购物车、收藏或下单时，前端跳转到登录页并携带原地址；登录成功后返回原页面继续操作。后端仍对所有受保护接口执行真实身份和角色校验。

## 业务边界

- 农户普通商品继续使用现有商品、购物车和农户订单流程。
- 平台只采购已审核通过且可正常销售的农户商品。
- 采购验收入库后，系统创建或补充独立的平台秒杀商品。
- 平台秒杀商品不进入普通商品分类，只通过 `/seckill` 展示。
- 本期只有一个固定的平台经营主体和一个中心仓。
- 秒杀订单抢购成功后直接进入待发货，不创建支付单。

## 核心数据

### 平台与资金

- `platform_business`：固定的平台经营主体。
- `platform_fund_account`：总余额、冻结金额和并发版本号。
- `platform_fund_ledger`：充值、冻结、释放和采购结算流水。

资金账户初始余额为 `0`。管理员只能通过“资金补充”操作增加余额，并填写金额、来源和原因；禁止直接修改余额。当前版本不实现月度预算和财务复核。

### 采购与仓库

- `platform_procurement`：采购单号、农户、来源商品、数量、采购单价、总金额、交付期限、状态和操作人。
- `platform_inventory`：平台商品的可用库存、活动冻结库存、订单锁定库存和并发版本号。
- `platform_stock_ledger`：采购入库、活动冻结、订单锁定、销售出库和取消恢复流水。

### 商品、活动与订单

现有 `product` 增加归属和销售模式：

```text
农户普通商品：owner_type=FARMER，sale_mode=NORMAL，farmer_id=农户 ID
平台秒杀商品：owner_type=PLATFORM，sale_mode=SECKILL_ONLY，farmer_id 为空
```

平台商品记录平台主体和来源农户商品。首次采购验收入库时复制来源商品的名称、分类、图片、描述和产地；再次采购同一来源商品时增加已有平台商品库存。

`product.stock` 继续作为农户普通商品的权威库存。平台商品的权威库存只保存在 `platform_inventory`；平台商品不得通过 `product.stock` 扣减，避免两处库存重复记账。

`seckill_activity` 只允许绑定平台自营秒杀商品。`orders` 增加卖家类型和平台主体，平台秒杀订单不再伪装成农户订单。

## 采购流程

采购状态：

```text
PENDING_FARMER  等待农户确认
ACCEPTED        已接受，农户库存和平台资金已锁定
IN_TRANSIT      农户已向中心仓发货
RECEIVED        平台已验收入库并完成结算
REJECTED        农户拒绝报价
RETURNING       平台拒收，商品正在退回
CANCELLED       采购已取消，库存和资金已恢复
```

管理员选择农户商品，填写采购数量、采购单价、交付期限和说明。创建采购单时不修改库存和资金。

农户接受时，在一个数据库事务中：

1. 条件扣减农户商品可售库存。
2. 检查平台可用资金。
3. 增加平台冻结资金。
4. 写入资金冻结流水。
5. 将采购单改为 `ACCEPTED`。

任一步失败则全部回滚。农户发货后状态变为 `IN_TRANSIT`。

管理员整单验收通过时：

1. 增加平台中心仓库存。
2. 写入采购入库流水。
3. 将冻结资金转为采购支出。
4. 写入采购结算流水。
5. 将采购单改为 `RECEIVED`。

农户库存已经在接受采购时扣减，验收入库时不得再次扣减。

接受后、发货前取消时，恢复农户库存并释放冻结资金。发货后拒收进入 `RETURNING`；农户确认收到退货后恢复库存、释放资金并改为 `CANCELLED`。本期只支持整单验收或整单退回。

## 平台库存

平台库存分为：

```text
available_stock          可创建活动的库存
activity_reserved_stock  已划给活动、尚未售出的库存
order_locked_stock       已下单、尚未发货的库存
```

三者之和是中心仓当前实物库存。所有变化必须写入库存流水，并使用条件更新防止负数和重复操作。

## 秒杀流程

### 创建与发布

管理员只能从平台可用库存创建活动，设置秒杀价、活动数量、开始时间和结束时间。创建草稿不占库存。

发布时：

```text
available_stock -= 活动数量
activity_reserved_stock += 活动数量
```

数据库冻结成功后预热 Redis。一个平台商品同一时间只能存在一个尚未结束的活动。

### 页面展示

- `PUBLISHED` 且未开始：显示“即将开始”和倒计时。
- 正在活动时间内：显示“立即抢购”。
- 库存为零但活动未结束：保留展示并标记“已售罄”。
- `ENDED` 和 `CANCELLED`：不在 `/seckill` 展示。
- 活动结束后的剩余平台库存可用于下一次秒杀，不进入普通商城销售。

### 直接购买

抢购请求通过 Redis Lua 原子检查库存和一人一单。数据库创建成功后：

```text
activity_reserved_stock -= 1
order_locked_stock += 1
订单状态 = PENDING_SHIPMENT
```

秒杀订单不创建支付单、不进入 `PENDING_PAYMENT`，也不执行未支付超时取消。数据库创建失败时，Lua 补偿恢复 Redis 库存和用户资格。

订单仍保存秒杀成交金额，用于页面展示和后续经营统计；当前没有真实收款，因此不会把订单金额自动增加到平台采购资金账户。采购资金只能通过带流水的资金补充增加，真实销售结算留到支付功能接入后实现。

### 取消和发货

买家只能取消属于自己且尚未发货的订单。取消使用条件更新，确保只执行一次。

活动仍在进行时：

```text
order_locked_stock -= 1
activity_reserved_stock += 1
Redis 活动库存 += 1
```

活动已经结束时：

```text
order_locked_stock -= 1
available_stock += 1
```

取消用户仍保留本次活动参与记录，不能再次抢购，避免反复占用库存。

管理员发货时 `order_locked_stock -= 1`，订单进入 `SHIPPED` 并写入销售出库流水。用户确认收货后订单进入 `COMPLETED`。

活动结束或取消时，尚未售出的 `activity_reserved_stock` 返回 `available_stock`；已生成订单的锁定库存不受影响。

## API

### 管理员

```text
GET    /api/admin/platform/funds
POST   /api/admin/platform/funds/top-ups

GET    /api/admin/procurements
POST   /api/admin/procurements
PATCH  /api/admin/procurements/{id}/cancel
PATCH  /api/admin/procurements/{id}/receive
PATCH  /api/admin/procurements/{id}/reject-receipt

GET    /api/admin/platform/inventory
GET    /api/admin/platform/inventory/ledger

GET    /api/admin/seckill
POST   /api/admin/seckill
PATCH  /api/admin/seckill/{id}/publish
PATCH  /api/admin/seckill/{id}/end
PATCH  /api/admin/seckill/{id}/cancel

GET    /api/admin/platform/orders
PATCH  /api/admin/platform/orders/{id}/ship
```

### 农户

```text
GET    /api/farmer/procurements
PATCH  /api/farmer/procurements/{id}/accept
PATCH  /api/farmer/procurements/{id}/reject
PATCH  /api/farmer/procurements/{id}/ship
PATCH  /api/farmer/procurements/{id}/confirm-return
```

### 买家与公开接口

```text
GET    /api/seckill
GET    /api/seckill/{id}
POST   /api/seckill/{id}/rush
PATCH  /api/orders/{orderId}/cancel
```

公开 `GET` 接口允许未登录访问。抢购和取消必须登录，并验证订单所有权。现有 `/api/seckill/{activityId}/cancel` 不再作为前端入口，避免活动 ID 和订单 ID 混淆。

## 页面

管理员后台新增：

- 平台采购。
- 采购资金。
- 中心仓库存。
- 秒杀管理。
- 平台订单。

农户工作台新增“平台采购”，支持查看报价、接受、拒绝、发货和确认退货。

买家继续通过首页“限时秒杀”进入 `/seckill`。订单列表和详情显示“平台自营”，不显示支付入口，发货前允许取消。

## 错误与安全

后端需要返回稳定错误码和中文提示，至少覆盖：

- 农户库存或平台资金不足。
- 采购单、活动或订单状态不允许当前操作。
- 平台可用库存不足。
- 商品已有未结束活动。
- 活动未开始、已结束或已售罄。
- 用户已经参加本次活动。
- 当前用户没有资源所有权或角色权限。
- Redis 或数据库失败并触发补偿。

采购接受、验收入库、活动库存划分、订单取消和发货都使用条件更新和幂等控制，重复请求不得重复扣款、入库、恢复库存或出库。

## 已有数据升级

这里的“数据迁移”是程序升级时自动给已有数据补充新标签，不是搬迁数据库，也不会删除原有商品和订单。

- 旧商品自动标记为“农户普通商品”。
- 旧订单自动标记为“农户订单”。
- 新增一个平台主体、一个中心仓和一个余额为 `0` 的采购资金账户。
- 旧农户秒杀活动保留为历史记录，统一视为已结束，不能继续抢购。

升级完成后，已有普通商城仍按原方式运行，新创建的平台采购和秒杀才使用新流程。

## 验证

后端测试覆盖：

- 采购接受时库存和资金同时成功或同时回滚。
- 并发采购不会产生负库存或负资金。
- 重复验收、取消、发布和发货保持幂等。
- 平台库存三种状态正确转换。
- 秒杀发布、抢购、售罄、取消及一人一单。
- 角色权限和资源所有权。
- Redis 或数据库失败补偿。

前端测试覆盖三端页面的加载、空状态、错误状态、状态操作和权限导航，并完成桌面端和移动端浏览器验收。

1000 并发压测使用独立测试环境、独立活动和 1000 个买家 Token。每个买家只发送一次抢购请求；主压测期间不取消、不发货，结束后立即对账 Redis、秒杀订单、平台活动库存和订单锁定库存。取消恢复使用单独测试场景。

## 暂不实现

- 真实支付和支付并发测试。
- 满减、折扣券等通用促销。
- 多仓库、库位和调拨。
- 部分验收和部分退货。
- 财务角色、预算周期和多级审批。
- 退款、售后和真实采购付款。
