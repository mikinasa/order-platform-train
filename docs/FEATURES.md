# 订单履约与抢购平台：功能与业务逻辑详解

> 本文以 `extend` 分支（功能最全）为基准，逐项说明系统现有功能、业务规则、技术实现、数据流转与一致性设计。
> 配套文档：`docs/模拟需求文档.md`（业务 PRD）、`docs/技术设计文档.md`（技术设计）、`docs/API-CONTRACT.md`（接口契约）、`docs/TASK-CARDS.md`（12 天任务卡）、`docs/LOCAL-SETUP.md`（部署手册）。

## 1. 项目定位与分支范围

基于 JeecgBoot 3.9.6 微服务版裁剪改造的教学实训项目，把订单履约、抢购、营销与售后做成一条真实可演示、可压测、可排障的业务主线。平台底座（登录、RBAC、字典、日志、代码生成器）作为黑盒提供，学生只围绕 `ord_*` 业务表与业务模块增量开发。

| 分支 | 定位 | 业务表 | 权限 | 主要差异 |
| --- | --- | --- | --- | --- |
| `main` | 学员起点基座 | 7 张 `ord_*`（空骨架 + `TODO DayN`） | 9 条 `order:` | 平台底座 + 空业务接口，供学员拉取后切 `dev/<姓名>` 开发 |
| `prd` | 12 天生产级基线完整参考 | 7 张 `ord_*` | 22 条 `order:` | 状态机、库存流水、Redis 缓存与 Lua 预扣、RabbitMQ 可靠消息、4 个 xxl-job、MinIO 商品图片、19 项接口回归 |
| `extend` | 基于 `prd` 的进阶扩展 | 13 张 `ord_*` + 39 张 `ACT_*`（Flowable） | 39 条 `order:` | 方案 A 电商交易闭环（地址快照、购物车批量下单、优惠券、退款单、限流审计）+ Flowable 分级审批流 |

下文除特别注明外，均指 `extend` 分支已实现的内容。

## 2. 总体架构与请求链路

### 2.1 服务与中间件

| 组件 | 端口 | 职责 |
| --- | --- | --- |
| MySQL 8 `orderplatform` | 3306 | 单库存放 `sys_*` 平台表、`xxl_job_*` 调度表、`ord_*` 业务表、Flowable `ACT_*` 表 |
| Nacos 3.2.2 | 8848 / 18080 | 配置中心（本地配置 `jeecg-dev.yaml` / `jeecg-gateway.yaml`）+ 服务注册发现；元数据入库 `nacos` 库 |
| Redis | 6379 | 登录验证码、Shiro 授权缓存、网关动态路由缓存、业务缓存、幂等键、Lua 预扣/限流、告警去重 |
| RabbitMQ | 5672 / 15672 | 订单创建事件主队列 `order.created.queue` 与死信队列 `order.dlx.queue` |
| xxl-job-admin | 9080 | 4 个业务定时任务调度，支持定时与手动立即执行 |
| MinIO | 9000 / 9001 | 商品图片对象存储，桶 `order-product`，`product/*` 支持匿名 GET |
| `jeecg-system-cloud-start` | 7001 | 登录、验证码、用户/角色/菜单/按钮权限、字典、操作日志；启动时把 `sys_gateway_route` 写入 Redis |
| `jeecg-demo-cloud-start` | 7002 | 业务服务，承载 `jeecg-module-order`、Flowable 引擎、RabbitMQ 消费者、xxl-job 执行器、MinIO 客户端 |
| `jeecg-cloud-gateway` | 9999 | 统一入口、JWT 鉴权、从 Redis 加载动态路由（须在 System 之后启动） |
| `jeecgboot-vue3` | 3100 | Vue3 + TypeScript + Ant Design Vue 管理后台，Vite 代理 `/jeecgboot` → 网关 9999 |

### 2.2 一次请求的完整链路

1. **登录**：前端请求 `/sys/randomImage/{checkKey}` 生成验证码并写入 Redis（60 秒有效，键为 `MD5(checkKey + signatureSecret) + 小写验证码`）；密码用 `AES-CBC`（`1234567890adbcde` / `1234567890hjlkew`）加密后提交 `/sys/login`；校验通过签发 JWT。
2. **鉴权**：前端每次请求带 `X-Access-Token`，网关校验 JWT 并转发到 `jeecg-system` 或 `jeecg-demo`；业务方法用 `@RequiresPermissions("order:xxx:yyy")` 校验按钮权限，前端按钮用 `v-auth` 控制显隐，授权结果缓存在 Redis `shiro:cache:*authorizationCache*`（新增权限入库后需清理该缓存）。
3. **追踪**：`OrderTraceFilter` 在业务服务入口读取或生成 16 位 `X-Trace-Id`，写入 MDC 并回填响应头；`OrderExceptionAdvice` 把 `traceId` 拼进异常消息；状态轨迹、业务审计与日志均记录该值。
4. **响应**：统一 `Result` 包装（`code / message / result / success / timestamp`），业务异常返回 `400 / 404 / 409 / 429 / 510`。

## 3. 功能全景图

| 业务域 | 已实现功能 | 核心后端类 | 前端页面 | 关键表 | 中间件 |
| --- | --- | --- | --- | --- | --- |
| 商品管理 | 分页/新增/编辑/逻辑删除、低库存阈值、MinIO 图片上传与旧对象清理 | `OrdProductController`、`OrdProductServiceImpl`、`MinioService` | `OrdProductList.vue` | `ord_product` | MinIO、Redis |
| 商品缓存 | 详情缓存、TTL 抖动、空值防穿透、互斥锁防击穿、写后删缓存、命中率计数（后端留存） | `OrdProductServiceImpl.getDetailCached` / `getCacheStats` | 页面不展示统计入口 | `ord_product` | Redis |
| 库存与流水 | 条件扣减/回滚、每次变更记借贷流水 | `OrdProductServiceImpl`、`StockLogRecorder` | `OrdStockLogList.vue` | `ord_product`、`ord_stock_log` | MySQL、Redis |
| 订单创建 | 单 SKU 下单、`requestId` 幂等、本地消息表、事务后发 MQ | `OrdOrderController.create`、`OrdOrderServiceImpl.createOrder` | `OrdOrderList.vue` | `ord_order`、`ord_order_item`、`ord_message_log`、`ord_audit_log` | MySQL、Redis、RabbitMQ |
| 抢购下单 | Redis + Lua 原子预扣 + MySQL 条件更新落库 + 失败补偿 | `OrdOrderServiceImpl.flashOrder` | 订单页抢购按钮 | 同上 | Redis Lua、MySQL |
| 购物车与批量下单 | 多 SKU 合并、一次提交多明细、地址快照、金额拆分、优惠券、清购物车 | `OrdCartController`、`OrdOrderServiceImpl.createBatch` | `OrdCartList.vue`、`OrdOrderList.vue` | `ord_cart`、`ord_order`、`ord_order_item`、`ord_coupon_user` | MySQL、Redis |
| 收货地址 | 地址增删改查、默认地址、下单瞬间快照 | `OrdAddressController` | `OrdAddressList.vue` | `ord_address`、`ord_order` | MySQL |
| 金额与优惠券 | 满减/折扣封顶、领券、核销、取消/超时/整单退款回退 | `OrdCouponService`、`OrdCouponController` | `OrdCouponList.vue` | `ord_coupon`、`ord_coupon_user` | MySQL、Redis Lua |
| 订单履约 | 状态机校验、支付/发货/完成/取消/超时关单、轨迹查询、CSV 导出、多条件筛选 | `OrderStatus`、`OrdOrderServiceImpl.transitionStatus` | `OrdOrderList.vue` | `ord_order`、`ord_order_status_log` | MySQL |
| 退款售后 | 整单/部分退款、审批通过回滚库存与券、驳回恢复原状态 | `OrdRefundController`、`OrdOrderServiceImpl.applyRefund/auditRefund` | `OrdRefundList.vue` | `ord_refund`、`ord_order`、`ord_stock_log` | MySQL |
| Flowable 审批 | BPMN 金额分级审批（客服→主管→财务）、待办、审批、流程轨迹、履约与售后直审 | `RefundWorkflowService`、`OrdRefundFlowController` | `OrdRefundList.vue` 待办/轨迹弹窗 | `ACT_*`（39 张）、`ord_refund.process_instance_id` | Flowable 8.0.0、MySQL |
| 可靠消息 | Confirm/Return、本地消息表状态机、幂等消费、站内信、死信重投、单条重投 | `OrderEventPublisher`、`OrderEventConsumer`、`OrderEventConsumeService`、`OrderDlqRetryService` | `OrdMessageList.vue` | `ord_message_log`、`sys_announcement` | RabbitMQ、MySQL |
| 调度任务 | 超时关单、日终对账、待发消息重投、低库存预警 | `OrderJobHandler` | `OrdReconcileList.vue` | `ord_reconcile_record`、`sys_announcement` | xxl-job、Redis |
| 限流与审计 | 注解式 Lua 原子限流、敏感字段写前脱敏审计 | `RateLimitAspect`、`OrderAuditService` | `OrdAuditList.vue` | `ord_audit_log` | Redis Lua、MySQL |
## 4. 核心业务逻辑详解

### 4.1 商品管理与 MinIO 图片上传

- 商品实体 `ord_product` 含 `sku_code / name / price / stock / version / warning_stock / image_url / status / del_flag`。`version` 用于乐观锁场景，`warning_stock` 是低库存预警阈值。
- 列表按名称模糊、状态精确过滤并分页；新增默认 `status=1, version=0`；编辑与删除都会调用 `evictCache()` 清详情与库存缓存。
- 图片上传 `POST /order/product/uploadImage`（`order:product:uploadImage`）：校验 `image/*` 与 5MB 上限 → 生成 `product/{productId}/{uuid}.{ext}` 对象写入 MinIO 桶 `order-product` → 拼接可匿名访问 URL 写入 `ord_product.image_url` → 清缓存 → 删除旧图片对象。删除商品时同样清理 MinIO 对象。
- 注意：MinIO 只用于商品业务，不切换 JeecgBoot 平台底座的 `uploadType: local`；`MinioConfig` 启动时确保桶存在并配置 `product/*` 匿名读策略。

### 4.2 商品详情缓存（四类经典缓存问题）

`OrdProductServiceImpl.getDetailCached(id)`：

1. **命中率统计（后端留存、页面隐藏）**：每次读取用 `INCR ord:cache:hit` / `ord:cache:miss` 计数，后端 `/order/product/cache/stats` 仍可返回 `hitCount / missCount / hitRate`，但前端入口与角色权限 `order:product:cacheStats` 已隐藏，不作为实训考核点。
2. **空值防穿透**：数据库查不到时写 `"__NULL__"`，TTL 30 秒；命中空值直接返回 `null`。
3. **互斥锁防击穿**：未命中时用 `SETNX ord:product:lock:{id} 1 EX 3` 抢锁；抢到锁后二次查缓存再回源，未抢到锁的线程休眠 50ms 递归重试。
4. **TTL 随机抖动防雪崩**：正常商品 TTL 为 `300 + random(60)` 秒，避免批量同时过期。
5. **写后删缓存**：`deductStockWithLog` / `rollbackStockWithLog` / `edit` / `delete` / `uploadImage` 均调用 `evictCache()` 删除 `ord:product:detail:{id}` 与 `ord:product:stock:{id}`，并同步把最新库存写入 `ord:product:stock:{id}`（TTL 10 分钟）供抢购 Lua 使用。

### 4.3 普通下单（单 SKU）

入口：`POST /order/order/create`，`@Valid` 校验 `{productId, quantity, requestId}`，`@RateLimit(order_create, 60/60s)`。事务内按顺序执行：

1. **幂等**：`SETNX idem:order:{requestId} 1 EX 30`，失败返回 `409 重复请求`；异常时删除该键，允许重试。
2. **商品校验**：商品存在且 `status=1`、`quantity>0`，金额 = `price × quantity`。
3. **写订单主表与明细**：生成 `ORD{毫秒时间戳}{4位随机}` 订单号，插入 `ord_order`（`CREATED`）与 `ord_order_item`。
4. **条件扣库存**：`UPDATE ord_product SET stock = stock - qty, version = version + 1 WHERE id = ? AND status = 1 AND stock >= qty`；更新行数为 0 抛 `409 库存不足`，整单事务回滚；按扣减前后库存写 `ord_stock_log`（`ORDER_DEDUCT`，负数）。
5. **本地消息表**：序列化 `OrderCreatedEvent(messageId, orderNo, userId, productId, quantity)` 写入 `ord_message_log(status=PENDING, payload=...)`。
6. **事务提交后发 MQ**：通过 `TransactionSynchronization.afterCommit()` 调用 `OrderEventPublisher.publishOrderCreated`，避免「事务回滚但消息已发出」。
7. **审计与日志**：写 `ord_audit_log(ORDER_CREATE)`，日志带 `traceId`。

### 4.4 抢购下单（Redis + Lua 原子预扣）

入口：`POST /order/order/flash`，`@RateLimit(order_flash, 30/60s)`，复用 `createOrderInternal(flash=true)`：

- 若 `ord:product:stock:{id}` 不存在，从 MySQL 加载当前库存并 `SETNX ... EX 600`。
- 执行 Lua 脚本原子完成「读库存 → 判断 → 扣减」：

```lua
local stock = tonumber(redis.call('GET', KEYS[1]))
if not stock then return -2 end      -- 库存键不存在
local qty = tonumber(ARGV[1])
if stock < qty then return -1 end    -- 库存不足
return redis.call('DECRBY', KEYS[1], qty)
```

- Redis 执行 Lua 期间串行原子执行，杜绝「查完库存到扣减之间被其他线程插队」导致的超卖。
- 后续 MySQL 条件扣库存是最终一致性落库；若事务中任何一步失败，catch 块执行 `compensateRedisStock()` 用 `INCRBY` 把预扣数量加回 Redis，并删除幂等键。
- Lua 是轻量级脚本语言，学生不需要系统学 Lua，只需理解「把多条 Redis 命令合成一个原子操作」的意义。

### 4.5 购物车与多明细批量下单（`extend` 新增）

- 购物车 `ord_cart` 以 `uk_user_product(user_id, product_id)` 保证同商品唯一；同商品再次加购自动累加数量。为避免逻辑删除记录与唯一键冲突，结算/删除/清空采用**物理删除**（`deletePhysicalByUserAndProduct` 等）。
- `POST /order/order/createBatch` 请求体包含 `addressId`、`couponId`、`requestId`、`items[]`，`@RateLimit(order_batch, 30/60s)`。事务内：
  1. 合并相同 SKU 并校验数量；
  2. `requestId` 幂等；
  3. 解析用户券 ID 或模板 ID（`OrdCouponService.resolveTemplateId`）；
  4. 加载地址并写入订单快照，加载商品计算 `goodsAmount`，调用 `OrdCouponService.apply()` 计算并核销折扣，得到 `totalAmount = goodsAmount - discountAmount`；
  5. 插入 `ord_order` 与多条 `ord_order_item`；
  6. 逐 SKU 执行 MySQL 条件扣库存并写多条 `ord_stock_log`；任一 SKU 库存不足则整单回滚；
  7. 物理删除已结算的购物车项；
  8. 写 `ord_message_log(PENDING)`、`afterCommit` 发 MQ、写 `ord_audit_log(ORDER_BATCH_CREATE)`（手机号脱敏）。
### 4.6 收货地址与订单快照

- `ord_address` 维护用户收货地址（省市区、详细地址、收货人、手机号、是否默认），`/order/address/*` 提供增删改查。
- 下单瞬间把 `receiver / phone / address` 拷贝进 `ord_order`，形成**订单快照**；后续用户修改或删除地址，历史订单的收货信息不变。

### 4.7 金额拆分与优惠券

- `ord_order` 区分 `goods_amount`（商品总额）、`discount_amount`（优惠金额）、`total_amount`（实付金额），并冗余 `coupon_id / coupon_code` 便于追溯。
- `ord_coupon` 为优惠券模板：`type=FIXED`（满 N 减 M）或 `type=PERCENT`（满 N 享 R 折并受 `max_discount` 封顶），含 `min_amount / total_count / used_count / start_time / end_time`。
- `ord_coupon_user` 为用户持有券：`UNUSED / USED`，记录 `use_order_no / use_time`。
- `OrdCouponService`：
  - `calcDiscount()` 按门槛、类型、封顶与不超过商品总额计算优惠额；
  - `claim()` 校验有效期、库存、限领，插入用户券并 `used_count + 1`（`@RateLimit(coupon_claim, 20/60s)` 防刷）；
  - `apply()` 在下单事务内以 `WHERE status='UNUSED'` 条件更新核销，返回优惠额；
  - `releaseByOrderNo()` 在订单取消、超时关单、整单退款通过时把券恢复 `UNUSED` 并回退模板 `used_count`。

### 4.8 订单状态机与状态轨迹

`OrderStatus.canTransition(from, to)` 统一限制合法流转：

```text
CREATED   -> PAID / CANCELLED / TIMEOUT
PAID      -> SHIPPED / CANCELLED / REFUNDING
SHIPPED   -> COMPLETED / REFUNDING
COMPLETED -> REFUNDING
REFUNDING -> REFUNDED / PAID / SHIPPED / COMPLETED（驳回时按轨迹恢复）
终态：COMPLETED / CANCELLED / TIMEOUT / REFUNDED；可申请退款的状态：PAID / SHIPPED / COMPLETED
```

- `transitionStatus()` 用 `UPDATE ... WHERE order_no = ? AND status = expectedCurrent` 做 CAS 更新，更新行数 0 抛 `409`，防并发重复支付/发货；每次变更写 `ord_order_status_log`（`from_status / to_status / operator / trace_id`）。
- `cancel(orderNo, bizType)`：终态直接返回；从 `CREATED` 取消时逐明细回滚库存（写 `ORDER_ROLLBACK` 或 `ORDER_TIMEOUT` 流水）并释放优惠券；支付后取消走状态机流转。
- `/order/order/export` 支持按状态与时间范围导出 UTF-8 BOM CSV（字段转义、上限 5000 行），写 `@AutoLog` 操作日志。

### 4.9 退款售后与 Flowable 分级审批

**退款单业务**（`extend`）：

- `POST /order/refund/apply`：校验订单状态可退款、无进行中的退款单；支持整单或指定 `productId + quantity` 部分退款，金额按明细单价计算；插入 `ord_refund(status=APPLYING)`，订单流转到 `REFUNDING`。
- `POST /order/refund/audit`：履约与售后直审。通过时按退款范围回滚库存（写 `ORDER_REFUND` 流水）、整单退款释放优惠券、订单置 `REFUNDED`；驳回时从 `ord_order_status_log` 找到进入 `REFUNDING` 前的状态并恢复。

**Flowable 审批流**（`extend` A6）：

- BPMN 2.0 定义 `processes/refund-approval.bpmn20.xml`，流程 key `refundApproval`，按退款金额经排他网关分级：

| 金额 | 审批节点 | 处理人变量 |
| --- | --- | --- |
| ≤ 200 | 客服初审 `service_review` | `serviceAssignee = lisi` |
| 200 < 金额 ≤ 1000 | 客服初审 → 主管审批 `manager_review` | `managerAssignee = lisi` |
| > 1000 | 客服初审 → 主管审批 → 财务审批 `finance_review` | `financeAssignee = wangwu` |

- 任一节点驳回走 `rejected_end`；全部通过走 `approved_end`。
- `RefundWorkflowService.start()` 在申请退款后自动启动流程实例，并把 `pi.getId()` 写入 `ord_refund.process_instance_id`；入口 `/order/refund/process/start` 可作补偿启动；`deployIfMissing()` 在流程定义缺失时自动补部署 BPMN。
- `pendingTasks(assignee)` 查 `ACT_RU_TASK` 活动待办并关联流程变量返回 `refundNo / orderNo / amount / reason`；`complete(taskId, approve, comment)` 严格校验 task.getAssignee()（无管理员代审后门），写入 `approved / comment / approver` 并完成任务：仍在流转时返回 `NEXT:<taskDefinitionKey>`（如 `NEXT:manager_review`），流程结束时通过查询 `approved_end` 历史节点判定结果，调用 `ordOrderService.auditRefund()` 联动库存与优惠券，返回 `APPROVED` / `REJECTED`。
- 履约与售后直审 `POST /order/refund/audit` 会先 `terminate()` 终止未结束的流程实例，避免 `ACT_RU_TASK` 悬挂；`/order/refund/process/status?refundNo=` 返回流程状态、活动节点与历史审批轨迹。
- Flowable 8.0.0 的 39 张 `ACT_*` 表由 `sql/flowable-schema.sql` 初始化（`ACT_GE_PROPERTY` 版本 `8.0.0.0`），`scripts/init-db.bat` 已包含导入步骤；Nacos `jeecg-dev.yaml` 配置 `history-level: audit`、`database-schema-update: true`、`process-definition-location-prefix: classpath:/processes/`。

### 4.10 RabbitMQ 可靠消息与死信运维

拓扑：`order.event.exchange`（Direct）→ `order.created.queue`（durable，绑定死信交换机 `order.dlx.exchange`）→ `order.dlx.queue`；事件体 `OrderCreatedEvent` 为 Java record，使用 `Jackson2JsonMessageConverter` 序列化。

- **发布端**：`RabbitTemplate.setMandatory(true)`；注册 `ConfirmCallback` 与 `ReturnsCallback`；`convertAndSend` 带 `CorrelationData(messageId)` 并等待 Confirm（3 秒超时）。Confirm 成功 `markSent()`，失败 `increaseRetry()` 且本地消息表保留 `PENDING`。
- **消费端**：手动 ACK；`OrderEventConsumeService.consume()` 在事务内通过 `markConsumed(messageId)` / `insertIfAbsent()` 保证 `message_id` 幂等；仅首次消费成功时写 `sys_announcement` + `sys_announcement_send` 站内信；异常时 `basicNack(tag, false, false)` 转入死信队列。
- **补偿入口**：`/order/order/dlq/retry?max=10` 调用 `OrderDlqRetryService` 把死信消息重新投回主队列并重发 `PENDING` 本地消息；`/order/message/retry/{messageId}` 按 `payload` 单条重投；xxl-job `retryPendingMessageJob` 定期批量重投。
- 状态机：`PENDING → SENT → CONSUMED`，`ord_message_log` 记录 `retry_count` 与 `payload`，前端 `OrdMessageList.vue` 可视化查询与运维。
### 4.11 xxl-job 定时任务

4 个 `@XxlJob` 处理器均在执行器 `jeecg-demo`（group=3，BEAN 模式），既可按 CRON 定时触发，也可在控制台 `http://localhost:9080/` 手动「立即执行」（`TriggerTypeEnum.MANUAL`，暂停状态也可手动触发）：

| JobHandler | CRON | 业务逻辑 |
| --- | --- | --- |
| `closeTimeoutOrderJob` | `0 0/5 * * * ?` | 扫描 30 分钟前仍为 `CREATED` 的订单（参数可覆盖分钟数），调用 `cancel(orderNo, "ORDER_TIMEOUT")` 关单、回滚库存、写超时流水与轨迹 |
| `dailyReconcileJob` | `0 0 2 * * ?` | 按 `biz_date` 汇总 `ord_order_item` 金额与 `ord_stock_log` 扣减金额，计算 `diff_amount`，`SUCCESS/DIFF` 幂等 upsert 到 `ord_reconcile_record` |
| `retryPendingMessageJob` | `0 0/2 * * * ?` | 扫描 `ord_message_log` 中 `PENDING` 记录，按 `payload` 补偿重发，默认每次最多 20 条 |
| `stockAlertJob` | `0 0/10 * * * ?` | 巡检 `stock < warning_stock` 在售商品，用 Redis `SETNX ord:stock:alert:{id} 1h` 去重，写「低库存预警」站内信 |

### 4.12 Redis Lua 限流与业务审计脱敏

- `@RateLimit(key, limit, window)` + `RateLimitAspect` 环绕通知，Lua 脚本 `INCR + EXPIRE` 原子计数：

```lua
local c = tonumber(redis.call('INCR', KEYS[1]))
if c == 1 then redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1])) end
return c
```

按 `ord:ratelimit:{key}:{username}` 维度，超限抛 `429`，并写 `ord_audit_log(RATE_LIMIT_REJECT)`。保护接口：`create` 60/60s、`flash` 30/60s、`createBatch` 30/60s、`coupon/claim` 20/60s。
- `OrderAuditService.record()` 写操作人、业务类型、业务号、`trace_id` 与 `detail`；写库前用正则 `1[3-9]\d{9}` 脱敏手机号为 `138****8000`，地址截断至 6 字后加 `****`，`detail` 最长 500 字符。`OrdAuditList.vue` 提供审计查询。

### 4.13 异常契约与链路追踪

- `OrderExceptionAdvice` 捕获业务服务的 `JeecgBootException`，返回 `Result.error(errCode, message + "(traceId=...)")`，统一错误码：400 参数错误、404 资源不存在、409 幂等/状态冲突/库存不足、429 限流、510 无权限、500 服务异常。
- 参数校验使用 `@Valid` + `CreateOrderRequest` 注解；`OrderTraceFilter` 以 `Ordered.HIGHEST_PRECEDENCE` 注入 MDC，串起网关、业务日志、状态轨迹与审计记录。

### 4.14 平台底座能力（黑盒复用）

登录验证码与 AES 密码、JWT + Shiro RBAC、菜单与按钮权限、`@AutoLog` 操作日志、数据字典、代码生成器、Feign、Swagger、动态网关路由（`sys_gateway_route` → Redis `sys:cache:cloud:gateway_routes` → Gateway）均来自 JeecgBoot 底座，不作为学生记忆重点。业务站内信复用平台 `sys_announcement` / `sys_announcement_send` 两张表。

### 4.15 教学业务角色与权限矩阵（extend）

| 账号 / 角色 | 业务域菜单（商品与营销 / 订单与交易 / 库存管理 / 运维中心） | 关键权限与职责 |
| --- | --- | --- |
| `admin` / 管理员 | 无（仅用户管理、角色管理） | `user_identity=1`，零 `order:` 权限，纯系统管理；xxl-job 调度控制台仍用 `admin/admin123` |
| `zhangsan` / 商品与营销运营 | 商品管理、优惠券 | 商品增删改、MinIO 图片、优惠券发布与上下架（`order:coupon:add/edit`） |
| `ceshi` / 商城客户 | 订单管理、收货地址、购物车、优惠券、售后退款 | 地址/购物车/领券/下单/抢购/批量下单/支付/取消/导出/轨迹/申请退款；商品只读选品但不显示商品管理菜单 |
| `lisi` / 履约与售后 | 订单管理、库存流水、售后退款 | 发货/完成、库存流水、退款初审与主管审批（`service_review`/`manager_review`）、直审（`order:refund:audit`） |
| `wangwu` / 运维与审计 | 对账记录、消息运维、售后退款、业务审计 | 对账、消息重投与死信重投、库存流水只读（隐藏菜单）、财务审批（`finance_review`）、业务审计 |

权限数据由 `sql/init.sql` 末尾「教学业务角色重排」段落维护；新增或调整权限后需清理 Redis `shiro:cache:*` 与 `sys:cache:*`。
## 5. 数据模型

### 5.1 13 张 `ord_*` 业务表

| 表名 | 说明 | 关键字段 / 约束 |
| --- | --- | --- |
| `ord_product` | 商品 SKU | `sku_code`、`price`、`stock`、`version`、`warning_stock`、`image_url`、`status` |
| `ord_order` | 订单主表 | `order_no`（唯一）、`request_id`、`status`、`goods_amount / discount_amount / total_amount`、`receiver / phone / address` 快照、`coupon_id / coupon_code` |
| `ord_order_item` | 订单明细 | `order_no`、`product_id`、`product_name`、`price`、`quantity`，支持一张订单多条 SKU |
| `ord_stock_log` | 库存流水 | `product_id`、`change_qty`、`before_stock / after_stock`、`biz_type`、`biz_no`（`ORDER_DEDUCT / ORDER_ROLLBACK / ORDER_TIMEOUT / ORDER_REFUND`） |
| `ord_order_status_log` | 状态轨迹 | `from_status / to_status`、`operator`、`trace_id`、`create_time` |
| `ord_message_log` | 本地消息表 | `message_id`（唯一）、`topic`、`status(PENDING/SENT/CONSUMED)`、`payload`、`retry_count` |
| `ord_reconcile_record` | 日终对账 | `biz_date`（唯一，保证幂等）、`order_amount / stock_amount / diff_amount`、`status(SUCCESS/DIFF)` |
| `ord_address` | 收货地址 | `user_id`、`receiver / phone / province / city / district / detail`、`is_default` |
| `ord_cart` | 购物车 | `uk_user_product(user_id, product_id)`、`quantity`、`selected` |
| `ord_coupon` | 优惠券模板 | `type(FIXED/PERCENT)`、`min_amount`、`discount_amount / discount_rate / max_discount`、`total_count / used_count`、有效期 |
| `ord_coupon_user` | 用户优惠券 | `coupon_id`、`user_id`、`status(UNUSED/USED)`、`use_order_no`、`use_time` |
| `ord_refund` | 售后退款单 | `refund_no`、`order_no`、`product_id`、`quantity`、`amount`、`status(APPLYING/APPROVED/REJECTED)`、`audit_by / audit_time`、`process_instance_id` |
| `ord_audit_log` | 业务审计日志 | `biz_type / biz_no`、`operator`、`detail`（脱敏）、`trace_id` |

`sql/order-tables.sql` 为 13 张表的权威 DDL，`sql/init.sql` 的业务表段与之完全一致；`sql/order-permissions.sql` 定义 39 条 `order:` 菜单与按钮权限；角色授权统一由 sql/init.sql 末尾「教学业务角色重排」段落维护（4 业务角色 + 系统管理员）。

### 5.2 Flowable 与平台表

- `sql/flowable-schema.sql`：Flowable 8.0.0 官方 MySQL 建表脚本汇总，39 张 `ACT_*` 表（`ACT_GE_*`、`ACT_RU_*`、`ACT_HI_*`、`ACT_RE_*`、`ACT_ID_*`），`ord_refund.process_instance_id` 与 `ACT_HI_PROCINST.ID_` 关联。
- `sql/init.sql` 单库合计 65 张表：`sys_*` 平台表 + 8 张 `xxl_job_*` + 13 张 `ord_*` + 39 张 `ACT_*` + 平台辅助表。
- `sql/nacos-schema.sql`：Nacos 3.2.2 MySQL 元数据库 13 张表。
## 6. 技术选型与落点映射

| 技术 | 版本 | 用在哪里 | 解决什么问题 |
| --- | --- | --- | --- |
| JDK 17 / Spring Boot | 17 / 4.1.0 | 全后端服务 | 基础运行环境（中文 Windows 统一加 `-Dfile.encoding=UTF-8`） |
| Spring Cloud / Alibaba | 2025.1.2 / 2025.1.0.0 | 微服务与 Nacos 3.2.2 | 配置中心、服务注册发现、负载均衡 |
| MyBatis-Plus / Druid | 3.5.16 / Druid | `ord_*` 全部 DAO | CRUD、条件构造器、LambdaUpdateWrapper 实现 CAS 更新、连接池 |
| Shiro 3.0.0 + JWT | 3.0.0 | 登录与所有接口 | 认证、RBAC 按钮权限、Redis 授权缓存 |
| Redis | 本机 | 验证码、幂等、缓存、Lua 预扣/限流、告警去重、路由缓存 | 高性能读写、原子操作、分布式去重 |
| Lua 脚本 | Redis 内嵌 | 抢购预扣、接口限流 | 多条命令合并为一次原子执行，防超卖与防刷 |
| RabbitMQ | 本机 | 下单异步事件、站内信、死信 | 事务后解耦，Confirm/Return + 本地消息表保证不丢，DLQ 兜底 |
| xxl-job | 内置 admin | 4 个定时任务 | 超时关单、日终对账、消息补偿、低库存告警，支持手动立即执行 |
| Flowable | 8.0.0 | 退款分级审批 | BPMN 2.0 流程定义、排他网关按金额路由、待办与历史轨迹 |
| MinIO Java SDK | 8.5.17 | 商品图片上传 | S3 兼容对象存储，替换/删除商品时同步清理对象 |
| Vue3 + TS + Vite + Ant Design Vue + Pinia | 3.9.6 前端底座 | 10 个业务页面 | 动态菜单、`v-auth` 按钮权限、表格表单交互 |
| MDC / `X-Trace-Id` | 自研过滤器 | 全业务链路 | 轻量链路追踪与异常定位 |

## 7. 关键一致性与并发设计

1. **幂等**：下单/批量下单用 Redis `SETNX idem:order:{requestId} 30s`；MQ 消费用 `ord_message_log.message_id` 唯一键；对账用 `biz_date` 唯一键 upsert；低库存告警用 Redis `SETNX 1h`。
2. **防超卖双层防护**：Redis + Lua 先做原子预扣（抢购场景挡掉大部分并发），MySQL 条件更新 `stock >= qty` 做最终落库校验；每次扣减/回滚都写 `ord_stock_log`，对账任务校验借贷平衡。
3. **事务与消息一致性**：本地消息表与业务写在同一个 MySQL 事务内，只有 `afterCommit` 才发 MQ；发失败保留 `PENDING` 由定时任务/手工接口补偿；消费端事务内写站内信并标记为 `CONSUMED`，异常入死信队列，实现「至少一次投递 + 消费端幂等」。
4. **缓存一致性**：所有写操作删详情与库存缓存，详情缓存用 TTL 抖动 + 空值 + 互斥锁应对穿透/击穿/雪崩；库存缓存由扣减/回滚后的最新值刷新。
5. **状态一致性**：`OrderStatus.canTransition()` + CAS 条件更新防并发非法流转；退款审批结束时统一调用 `auditRefund()` 联动库存/券/状态，履约与售后直审先终止 Flowable 实例防止双写与悬挂任务。
6. **限流与审计**：高频接口前置 Lua 原子限流，超限写审计返回 429；所有关键业务写 `ord_audit_log` 并脱敏手机号与地址。

## 8. 端到端时序

### 8.1 下单与异步通知

```mermaid
sequenceDiagram
    participant U as 前端/Vue3
    participant G as Gateway(9999)
    participant D as Demo(7002)
    participant R as Redis
    participant M as MySQL
    participant Q as RabbitMQ
    U->>G: POST /order/order/create (X-Access-Token)
    G->>D: JWT校验后转发
    D->>R: SETNX idem:order:{requestId}
    D->>M: 事务：插入ord_order/ord_order_item + 条件扣库存 + ord_stock_log + ord_message_log(PENDING)
    D-->>Q: afterCommit 发布 OrderCreatedEvent
    Q-->>D: ConfirmCallback ack
    D->>M: markSent(SENT)
    Q->>D: 消费 order.created.queue
    D->>M: 事务：markConsumed + 写sys_announcement站内信
    D-->>Q: basicAck
    D-->>U: Result(orderNo, X-Trace-Id)
```

### 8.2 退款分级审批

```mermaid
sequenceDiagram
    participant U as 前端/OrdRefundList
    participant D as Demo(7002)
    participant F as Flowable(ACT_*)
    participant M as MySQL
    U->>D: POST /order/refund/apply
    D->>M: 插入ord_refund(APPLYING) + 订单转REFUNDING
    D->>F: startProcessInstanceByKey(refundApproval, 含amount)
    F->>M: 写process_instance_id与ACT_RU_TASK(客服初审)
    U->>D: GET /order/refund/tasks
    D->>F: 查询活动待办
    U->>D: POST /order/refund/tasks/complete (逐节点审批)
    D->>F: taskService.complete(taskId, {approved,...})
    alt 金额 > 200 且通过
        F->>F: 网关路由到主管/财务审批
        D-->>U: NEXT:manager_review / NEXT:finance_review
    else 流程结束
        D->>M: auditRefund() 回滚库存与优惠券或恢复订单原状态
        D-->>U: APPROVED / REJECTED
    end
```

## 9. 验证方式与运行入口

| 项目 | 命令 / 入口 | 当前结果 |
| --- | --- | --- |
| 一键建库 | `scripts\init-db.bat`（导入 `sql/init.sql` + `sql/flowable-schema.sql`） | 65 张表、13 张 `ord_*`、39 张 `ACT_*`、39 条 `order:` 权限、4 个 xxl-job |
| 后端编译与单测 | `mvn -pl jeecg-boot-module/jeecg-module-order test -DskipTests=false` | 13/13 通过 |
| 前端构建 | `npm run build`（`jeecgboot-vue3`） | 通过 |
| 基线接口回归 | `scripts\api-regression.ps1` | 19/19 PASS |
| 方案 A 回归 | `scripts\extend-regression.ps1` | 22/22 PASS |
| Flowable 审批回归 | `scripts\flowable-regression.ps1` | 16/16 PASS（一/二/三级路径与驳回恢复） |
| 压测与故障造数 | `scripts\stress-test.ps1`、`scripts\fault-inject.ps1` | 10 并发 10/10 成功，P95 约 431ms；PENDING 注入可重投恢复 |

访问入口：前端（业务账号 admin/zhangsan/ceshi/lisi/wangwu，密码均为 admin123；admin 仅系统管理） `http://localhost:3100`、xxl-job `http://localhost:9080/`、RabbitMQ `http://localhost:15672`、MinIO `http://localhost:9001`（minioadmin/minioadmin123）、Nacos `http://localhost:18080`。

## 10. 教学分层与代码位置索引

**简单 CRUD 部分**（适合 Day1～3 练手）：`OrdAddressController`、`OrdCartController`、`OrdCouponController.list`、`OrdProductController` 的 `list/add/edit/delete/queryById`；只读查询页 `OrdStockLogController`、`OrdReconcileController`、`OrdAuditController`、`OrdMessageController.list`。

**业务逻辑与中间件部分**（`prd` 主线与 `extend` 拔高）：`OrdOrderServiceImpl`（下单、抢购、批量下单、状态机、退款）、`OrdProductServiceImpl`（缓存与 Lua 预扣）、`OrdCouponService`（核销与回退）、`RefundWorkflowService`（Flowable 分级审批）、`OrderEventPublisher` / `OrderEventConsumer` / `OrderEventConsumeService` / `OrderDlqRetryService`（可靠消息）、`OrderJobHandler`（调度任务）、`RateLimitAspect` / `OrderAuditService`（限流与审计）、`MinioService`（对象存储）。

学习顺序建议：学得慢的学员先完成 `main → prd` 的 12 天基线，掌握状态机、缓存/Lua、可靠消息与调度后再对照 `extend` 学习电商闭环与 Flowable 审批流。