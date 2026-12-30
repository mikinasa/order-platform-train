# 订单履约与抢购平台 · 技术设计文档

| 项目 | 内容 |
| --- | --- |
| 对应需求 | `docs/REQUIREMENTS.md`（FR-01 ～ FR-29） |
| 文档版本 | V1.1（同步角色权限重排） |
| 编写方 | 技术负责人 |
| 代码基线 | `main` 为学员起点基座；`prd` 为完整参考实现 |

## 一、技术选型与架构

### 1.1 技术栈

| 层次 | 选型 | 用途 |
| --- | --- | --- |
| 后端语言与框架 | JDK 17 · Spring Boot 4.1.0 · Spring Cloud 2025.1.2 · Spring Cloud Alibaba 2025.1.0.0 | 微服务基础框架 |
| 服务注册与配置 | Nacos 3.2.2（MySQL 持久化） | 服务发现、`jeecg-dev.yaml` 配置中心 |
| 网关 | Spring Cloud Gateway + 动态路由 | 统一入口、JWT 鉴权、路由来自 `sys_gateway_route` → Redis |
| 权限与安全 | Apache Shiro 3.0 + JWT + Redis 授权缓存 | 登录认证、`@RequiresPermissions` 接口级鉴权 |
| 持久层 | MyBatis-Plus 3.5.16 + Druid + dynamic-datasource | CRUD、条件构造、分页、SQL 监控 |
| 数据库 | MySQL 8（单库 `orderplatform`） | 平台表 + 调度表 + `ord_*` 业务表 |
| 缓存与原子操作 | Redis + Lua | 商品详情缓存、原子预扣库存、告警去重 |
| 异步消息 | RabbitMQ（Confirm/Return + 手动 ACK + 死信队列） + 本地消息表 | 下单事件可靠投递与消费补偿 |
| 定时任务 | xxl-job（调度表与业务同库） | 超时关单、待发重投、日终对账、低库存巡检 |
| 对象存储（拓展） | MinIO 社区版 AGPLv3 + Java SDK `io.minio:minio:8.5.17` | 商品图片上传、匿名只读访问、旧对象清理 |
| 前端 | Vue3 + TypeScript + Vite + Ant Design Vue + Pinia + Vue Router | 管理后台、动态菜单、`v-auth` 按钮权限 |
| 测试与工程脚本 | JUnit 5 + Mockito；PowerShell 回归/压测/故障注入脚本 | 单测、端到端回归、压测、故障演练 |

已裁剪技术：积木报表、ChatBI、AI RAG/AI 应用平台、低代码在线表单与报表、Quartz、OAuth2/第三方登录、对象存储与云厂商 SDK、官方示例与演示数据。平台底座表作为黑盒，学生只掌握 `ord_*` 表与核心权限表关系。

### 1.2 部署与调用链路

```text
Vue3 (3100) --/jeecgboot--> Gateway (9999) -- JWT/动态路由 --> Demo (7002, jeecg-module-order)
                                          \--> System (7001, 登录/RBAC/字典/日志)
Demo --> MySQL(orderplatform) / Redis / RabbitMQ / xxl-job 执行器 --> xxl-job-admin (9080)
Nacos (8848/18080) 提供配置与注册；启动顺序：Nacos → System → Demo → Gateway
```

### 1.3 业务模块分层（`jeecg-boot/jeecg-boot-module/jeecg-module-order`）

| 包 | 职责 |
| --- | --- |
| `controller` | REST 接口、参数校验（`@Valid`）、权限注解（`@RequiresPermissions`）、导出 |
| `service` / `service.impl` | 事务边界、状态机流转、库存扣减与回滚、缓存读写、补偿逻辑 |
| `entity` / `mapper` | 7 张 `ord_*` 表映射与聚合 SQL（金额汇总、按消息 ID 查询） |
| `constant.OrderStatus` | 订单状态枚举与 `canTransition(from, to)` 状态机规则 |
| `mq` | `OrderCreatedEvent`、发布者（本地消息表 + Confirm/Return）、消费者（幂等 + 手动 ACK + 死信重投） |
| `job.OrderJobHandler` | 4 个 xxl-job 任务处理器 |
| `support` | `OrderTraceFilter`（MDC + `X-Trace-Id`）、`OrderExceptionAdvice`、`StockLogRecorder` |
| `minio`（拓展） | `MinioProperties`、`MinioConfig`（建桶+只读策略）、`MinioService`（上传/清理） |

## 二、数据库设计

统一命名规则：业务表 `ord_` 前缀；主键 `varchar(36)` 字符串；统一审计字段 `create_by / create_time / update_by / update_time`，业务表用 `del_flag` 逻辑删除；字符集 `utf8mb4`。建表脚本 `sql/order-tables.sql`，并已同步进 `sql/init.sql`。

### 2.1 表清单与关系

| 表名 | 说明 | 关键关系 |
| --- | --- | --- |
| `ord_product` | 商品 SKU 与库存 | 被订单明细、库存流水引用 |
| `ord_order` | 订单主表 | `order_no` 唯一，被明细/流水/轨迹引用 |
| `ord_order_item` | 订单明细 | `order_no` → `ord_order.order_no`；`product_id` → `ord_product.id` |
| `ord_stock_log` | 库存流水 | `product_id`；`biz_no` = `order_no` |
| `ord_order_status_log` | 订单状态流转轨迹 | `order_no` → `ord_order.order_no` |
| `ord_message_log` | 本地消息表与消费幂等记录 | `message_id` 唯一；`payload` 存事件 JSON |
| `ord_reconcile_record` | 日终对账记录 | `biz_date` 唯一，幂等 upsert |

### 2.2 核心表字段设计

**`ord_product` 实训商品 SKU**（FR-01/02/04/06/07/29）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | varchar(36) PK | 商品 ID |
| `sku_code` | varchar(64) UNIQUE | SKU 编码 |
| `name` / `category` | varchar(128) / varchar(64) | 名称、类目 |
| `price` | decimal(10,2) | 单价 |
| `stock` | int | 可售库存；扣减使用条件更新 `stock >= quantity` |
| `status` | tinyint | 1 上架 / 0 下架 |
| `version` | int | 乐观锁版本号 |
| `warning_stock` | int DEFAULT 10 | 低库存预警阈值（FR-04） |
| `image_url` | varchar(512) DEFAULT NULL | 商品图片 URL（FR-29，MinIO 桶内对象地址） |
| 审计字段 | varchar/datetime/char | `create_by`、`create_time`、`update_by`、`update_time`、`del_flag` |

索引：`uk_sku_code`、`idx_status`。

**`ord_order` 实训订单主表**（FR-05/09/10/11/13/14/19）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | varchar(36) PK | 主键 |
| `order_no` | varchar(64) UNIQUE | 业务订单号 |
| `user_id` | varchar(36) | 下单用户 |
| `total_amount` | decimal(10,2) | 订单金额 |
| `status` | varchar(32) | CREATED/PAID/SHIPPED/COMPLETED/CANCELLED/TIMEOUT |
| `pay_time` | datetime | 支付时间 |
| 审计字段 | varchar/datetime/char | 同上 |

索引：`uk_order_no`、`idx_create_status(create_time,status)`（超时关单与日期筛选）、`idx_user_status(user_id,status)`。

**`ord_order_item` 实训订单明细**（FR-08/21）

`id`、`order_no`、`product_id`、`product_name`、`price`、`quantity` + 审计字段；索引 `idx_order_no`。对账 SQL 通过 `JOIN ord_order` 过滤有效订单后 `SUM(price * quantity)`。

**`ord_stock_log` 实训库存流水**（FR-06/07/11/19/21/23）

`id`、`product_id`、`change_amount`（正入库负出库）、`before_stock`、`after_stock`、`biz_type`（`ORDER_DEDUCT` / `ORDER_ROLLBACK` / `ORDER_TIMEOUT`）、`biz_no`（订单号）+ 审计字段；索引 `idx_product_id`、`idx_biz_no`。对账 SQL 按 `biz_type='ORDER_DEDUCT'` 关联明细计算 `SUM(ABS(change_amount) * price)`。

**`ord_order_status_log` 订单状态流转轨迹**（FR-12）

`id`、`order_no`、`from_status`、`to_status`、`operator`、`reason`、`trace_id` + 审计字段；索引 `idx_order_no`。每次 `transitionStatus()` 成功后写入一条记录，形成不可篡改的履约轨迹。

**`ord_message_log` 本地消息与幂等记录**（FR-15/16/17/18/20）

`id`、`message_id` UNIQUE、`topic`、`status`（`PENDING` / `SENT` / `CONSUMED`）、`payload`（事件 JSON，供补偿重投）、`retry_count` + 审计字段；索引 `uk_message_id`。发布前写 `PENDING`，Confirm 成功置 `SENT`，消费端幂等落库后置 `CONSUMED`。

**`ord_reconcile_record` 日终对账记录**（FR-21/22）

`id`、`biz_date` UNIQUE、`order_count`、`total_amount`、`order_amount`（有效订单明细金额合计）、`stock_amount`（有效扣减库存流水金额合计）、`diff_amount`（差额）、`status`（`SUCCESS` / `DIFF`）+ 审计字段；`uk_biz_date` 保证任务重复执行幂等 upsert。

## 三、核心功能实现方案（与需求编号一一对应）

### 3.1 商品详情缓存与命中率（FR-01 ～ FR-04）

- **缓存键**：`ord:product:detail:{id}`；TTL 基础值加随机抖动，避免批量商品同时过期造成雪崩。
- **防穿透**：查询不存在商品写空值占位（短 TTL），阻止同一 ID 反复打到 MySQL。
- **防击穿**：缓存未命中时用 Redis `SETNX ord:product:lock:{id}` 互斥锁，仅获得锁的线程回源数据库并回填缓存。
- **写后删缓存**：`add` / `edit` / `delete` 成功后删除详情与库存相关缓存，保证写后立即读到新值。
- **命中率统计**：Redis 计数 `ord:cache:hit` / `ord:cache:miss`，`GET /order/product/cache/stats` 返回 `hitCount`、`missCount`、`hitRate`。
- **低库存告警**：`stockAlertJob` 扫描上架且 `stock < warning_stock` 的商品，用 `SETNX ord:stock:alert:{id}` 1 小时去重，写 `sys_announcement`（`notice_type='system'`）与 `sys_announcement_send`（`user_id` 取 `sys_user.id`）给商品与营销运营 `zhangsan`。

### 3.2 下单、库存扣减与抢购（FR-05 ～ FR-08、FR-25）

- **下单幂等**：`requestId` 唯一约束，命中已有订单直接返回原订单，避免重复下单；`@Valid` 校验 `productId`、`quantity >= 1`、`requestId` 非空。
- **普通下单**：事务内执行 MySQL 条件更新 `UPDATE ord_product SET stock = stock - #{qty}, version = version + 1 WHERE id = #{id} AND status = 1 AND stock >= #{qty}`，影响行数为 0 则抛「库存不足」；同步写 `ord_order`、`ord_order_item`、`ord_stock_log(ORDER_DEDUCT)` 与本地消息表 `ord_message_log(PENDING)`。
- **抢购下单（`flash`）**：用 Redis + Lua 脚本把「查库存 → 判断 → 扣减」合并为一次原子执行，脚本返回 `1` 成功、`-1` 库存不足、`-2` 商品不存在/下架；Lua 预扣成功后进入 MySQL 落库，若落库失败则执行 `compensateRedisStock()` 归还预占库存，保证 Redis 与 MySQL 最终一致。
- **库存流水**：扣减与回滚统一由 `StockLogRecorder` 写入 `ord_stock_log`，记录前后库存与业务单号，保证借贷平衡可核对。

Lua 预扣核心逻辑（示例）：

```lua
local stock = tonumber(redis.call('GET', KEYS[1]))
if stock == nil then return -2 end
if stock < tonumber(ARGV[1]) then return -1 end
redis.call('DECRBY', KEYS[1], ARGV[1])
return 1
```

### 3.3 订单状态机与履约轨迹（FR-09、FR-10、FR-11、FR-12、FR-13、FR-14）

- **状态机**：`OrderStatus.canTransition(from, to)` 集中定义合法流转，非法流转抛业务异常（HTTP 409）；所有状态写入经过 `OrdOrderServiceImpl.transitionStatus()`，禁止散落的 `UPDATE status`。
- **状态轨迹**：每次成功流转写 `ord_order_status_log`，含 `from_status`、`to_status`、`operator`、`reason`、`trace_id`，前端弹窗按 `order_no` 查询。
- **取消与回滚**：仅 `CREATED` / `PAID` 可取消，事务内回滚库存并写 `ORDER_ROLLBACK` 流水；`SHIPPED` / `COMPLETED` 拒绝取消。
- **筛选与导出**：`OrdOrderController.buildQuery()` 复用筛选条件（状态、订单号、用户、创建时间范围）；`export` 输出 UTF-8 BOM CSV（写 `\uFEFF` 防 Excel 中文乱码）、字段转义、默认上限 5000 行，需 `order:order:export` 权限并记录 `@AutoLog`。

### 3.4 异步通知与可靠消息（FR-15、FR-16、FR-17、FR-18）

```text
下单事务：写订单/明细/流水 + ord_message_log(PENDING, payload=事件JSON)
   ↓ 事务提交后（TransactionSynchronization.afterCommit）
发布者：RabbitTemplate 发送 → ConfirmCallback / ReturnCallback
   ├─ 成功：markSent → 消费端幂等处理 → markConsumed → 写 sys_announcement（notice_type=system，收件人为下单客户 sys_user.id）
   └─ 失败：保留 PENDING，由 retryPendingMessageJob 或 /order/order/dlq/retry 重投
消费端：手动 ACK；业务异常 basicNack 入 order.dlx.queue；重复 message_id 直接 ACK
```

- **消息体**：`OrderCreatedEvent` 为 Java record，队列注册 `Jackson2JsonMessageConverter` 序列化为 JSON。
- **幂等**：消费前查 `ord_message_log.message_id`，已 `CONSUMED` 直接确认，避免重复站内信。
- **补偿重投**：`payload` 保存事件 JSON，`OrderEventPublisher.retryOne(messageId)` 支持按单条重投；`OrderDlqRetryService` 支持死信批量重投与 `PENDING` 重发。
- **消息运维台**：`GET /order/message/list`、`POST /order/message/retry/{messageId}` 与前端页面展示状态与重试次数。

### 3.5 定时任务与对账（FR-19、FR-20、FR-21、FR-22、FR-23）

| 任务（`OrderJobHandler`） | 调度 | 实现要点 |
| --- | --- | --- |
| `closeTimeoutOrderJob` | 每分钟 | 扫描 30 分钟前仍处于 `CREATED` 的订单，走状态机置 `TIMEOUT`，回滚库存并写 `ORDER_TIMEOUT` 流水 |
| `retryPendingMessageJob`（FR-20） | 每分钟 | 扫描 `ord_message_log.status='PENDING'` 按 `payload` 重发并累加 `retry_count` |
| `dailyReconcileJob` | 每日 | 计算 `order_amount`、`stock_amount`、`diff_amount`，按 `biz_date` 唯一键幂等 upsert 到 `ord_reconcile_record`，差额非 0 标 `DIFF` |
| `stockAlertJob` | 每 10 分钟 | 扫描低库存商品，Redis SETNX 1 小时去重后写站内信告警 |

### 3.6 异常契约与可观测（FR-24、FR-26、FR-27、FR-28）

- `OrderTraceFilter` 从请求头读取/生成 `X-Trace-Id` 写入 MDC，并回写响应头；`OrderExceptionAdvice` 捕获业务异常，返回统一 `Result` 错误体并附带 `(traceId=...)`。
- 单测：`OrderStatusTest`（状态机全组合）、`OrdOrderServiceImplTest`（幂等、补偿、回滚、轨迹、非法流转），共 9 个用例。
- 工程脚本：`scripts/api-regression.ps1`（19 项接口回归）、`scripts/stress-test.ps1` + `OrderStressRunner.cs`（并发梯度压测）、`scripts/fault-inject.ps1`（pending/timeout/lowstock/dlq/all 故障造数）、`scripts/common.ps1`（登录与验证码/AES 封装）。

### 3.7 商品图片上传与对象存储（FR-29，拓展）

- 部署与配置：使用 MinIO GNU AGPLv3 社区版（不引入 Docker），由 `scripts/start-minio.bat` 启动，默认 `9000` API / `9001` 控制台，账号 `minioadmin / minioadmin123`；Nacos `jeecg-dev.yaml` 的 `minio` 节点保存 `endpoint/access-key/secret-key/bucket`（默认桶 `order-product`）。
- 自动建桶与只读策略：`MinioConfig` 在启动时创建桶并为 `product/*` 设置匿名 `s3:GetObject` 策略，使 `ord_product.image_url` 可直接展示；MinIO 未启动时仅告警，不阻塞 Demo 启动。
- 上传接口：`POST /order/product/uploadImage`（multipart：`productId`、`file`，权限 `order:product:uploadImage`）。校验 `image/*` 与 5MB 上限，对象路径 `product/{productId}/{uuid}.{ext}`，写 `ord_product.image_url` 并删除详情缓存。
- 生命周期清理：替换图片时删除旧 MinIO 对象，删除商品时同步清理对象，避免孤儿文件；上传失败返回业务错误码 400/500。
- 前端：`OrdProductList.vue` 展示缩略图列与上传按钮（`v-auth` 受权限控制），`order.api.ts` 通过 `defHttp.uploadFile` 调用。

## 四、接口与权限设计

所有接口经网关 `/jeecgboot` 代理，携带 `X-Access-Token`；按钮权限由后端 `@RequiresPermissions` 与前端 `v-auth` 双向校验，权限定义见 `sql/init.sql` 与 `sql/order-permissions.sql`。新增权限入库后须清理 Redis `shiro:cache:*authorizationCache*`，否则接口仍返回 510。

**角色授权矩阵（`sql/init.sql` 末尾「教学业务角色重排」段落）**

| 角色（`sys_role.role_code`） | 账号 | 默认首页（`sys_role_index`） | 实训业务菜单 / 权限边界 |
| --- | --- | --- | --- |
| `admin` | `admin` | `/system/user` | 仅用户管理/角色管理，零 `order:` 权限，不参与实训业务 |
| `product_manager` | `zhangsan` | `/order/OrdProductList` | 商品管理（增删改查、图片、缓存统计、低库存预警） |
| `customer` | `ceshi` | `/order/OrdOrderList` | 订单管理（下单/抢购/支付/取消/导出/轨迹），商品仅只读选品按钮（`order_product_readonly` 隐藏菜单） |
| `fulfillment` | `lisi` | `/order/OrdOrderList` | `main` 基座不预置；`prd` 起负责订单发货/完成与库存流水 |
| `ops_audit` | `wangwu` | `/order/OrdReconcileList` | `main` 基座不预置；`prd` 起负责对账记录、消息运维与死信重投 |

前端菜单由 `GET /sys/permission/getUserPermissionByToken`（`X-Version: v3`）返回，按钮由 `v-auth` 控制，接口由 `@RequiresPermissions` 兜底；调整权限后须清理 Redis `shiro:cache:*authorizationCache*` 与 `sys:cache:*`。

| 方法 | 路径 | 权限编码 | 覆盖需求 |
| --- | --- | --- | --- |
| GET | `/order/product/list` | `order:product:list` | FR-01 |
| GET | `/order/product/queryById/{id}` | `order:product:detail` | FR-02 |
| GET | `/order/product/cache/stats` | `order:product:cacheStats` | FR-03 |
| POST | `/order/product/uploadImage`（multipart：`productId`、`file`） | `order:product:uploadImage` | FR-29（拓展） |
| POST / PUT / DELETE | `/order/product/add`、`/edit`、`/delete/{id}` | `order:product:add/edit/delete` | FR-01/04 |
| GET | `/order/order/list` | `order:order:list` | FR-13 |
| GET | `/order/order/export` | `order:order:export` | FR-14 |
| GET | `/order/order/queryById/{id}`、`/items/{orderNo}` | `order:order:detail` | FR-08 |
| GET | `/order/order/traces/{orderNo}` | `order:order:traces` | FR-12 |
| POST | `/order/order/create` | `order:order:create` | FR-05/06/15/25 |
| POST | `/order/order/flash` | `order:order:flash` | FR-07 |
| POST | `/order/order/pay/{orderNo}` | `order:order:pay` | FR-09/10 |
| POST | `/order/order/ship/{orderNo}` | `order:order:ship` | FR-09/10 |
| POST | `/order/order/complete/{orderNo}` | `order:order:complete` | FR-09/10 |
| POST | `/order/order/cancel/{orderNo}` | `order:order:cancel` | FR-09/11 |
| POST | `/order/order/dlq/retry?max=10` | `order:order:dlqRetry` | FR-16/18 |
| GET | `/order/stock/log/list` | `order:stock:list` | FR-23 |
| GET | `/order/reconcile/list` | `order:reconcile:list` | FR-22 |
| GET / POST | `/order/message/list`、`/order/message/retry/{messageId}` | `order:message:list`、`order:message:retry` | FR-18 |

前端页面位于 `jeecgboot-vue3/src/views/order/`：`OrdProductList.vue`（含 `warningStock` 与缓存命中率）、`OrdOrderList.vue`（筛选、导出、轨迹、发货、完成）、`OrdStockLogList.vue`、`OrdReconcileList.vue`、`OrdMessageList.vue`；请求封装在 `order.api.ts`。`defHttp` 自动解包 `Result.result`，`BasicTable` 读取 MyBatis-Plus `Page` 的 `records` / `total`。

## 五、需求—设计追踪矩阵

| 需求编号 | 主要实现位置 | 验收方式 |
| --- | --- | --- |
| FR-01 ～ FR-04 | `OrdProductServiceImpl`、`OrdProductController`、`stockAlertJob` | 增删改查、改后读新值、`cache/stats`、低库存站内信 |
| FR-05 ～ FR-08 | `OrdOrderServiceImpl`、`OrdProductServiceImpl`、`OrderStatus` | 下单幂等、库存不为负、Lua 失败补偿、明细查询 |
| FR-09 ～ FR-14 | `OrderStatus`、`OrdOrderServiceImpl`、`OrdOrderController`、`OrdOrderStatusLogMapper` | 非法流转 409、轨迹条数、筛选与 CSV 中文 |
| FR-15 ～ FR-18 | `OrderEventPublisher`、`OrderEventConsumer`、`OrderDlqRetryService`、`OrdMessageLogMapper` | PENDING→SENT→CONSUMED、重投、重复投递不重复通知 |
| FR-19、FR-20、FR-21、FR-22、FR-23 | `OrderJobHandler`、4 个 Mapper 聚合 SQL | xxl-job 手动触发后核对关单/对账 DIFF/重发/告警 |
| FR-24、FR-26、FR-27、FR-28 | `OrderTraceFilter`、`OrderExceptionAdvice`、`scripts/*`、`docs/TROUBLESHOOTING.md` | 响应带 traceId、单测 9/9、回归 19/19、压测与故障演练 |
| FR-29 | `MinioConfig`、`MinioService`、`OrdProductController`、`OrdProductList.vue` | 上传后 `image_url` 写入且匿名 GET 可读；非图片/超 5MB 返回 400；替换与删除清理旧对象 |

## 六、关键设计权衡与风险

1. **库存一致性**：普通下单用 MySQL 条件更新强一致；抢购用 Redis + Lua 预扣降低数据库行锁竞争，落库失败必须补偿回滚，代价是允许短暂预占不一致，最终以 MySQL 为准。
2. **事务与消息**：消息表写在下单事务内，发布放在 `afterCommit`，避免「事务回滚但消息已发」；若 MQ 不可用，消息保持 `PENDING` 由定时任务补偿，因此通知存在秒级到分钟级延迟，符合需求允许异步的约定。
3. **缓存一致性**：采用写后删缓存而非双写，避免并发写导致脏数据；极端并发下允许一次回源读旧值后被后续删除修正。
4. **对账口径**：仅统计有效订单（排除 `CANCELLED` / `TIMEOUT`）的明细金额与 `ORDER_DEDUCT` 流水金额；差异记录为 `DIFF` 供人工排查，不自动篡改业务数据。
5. **权限生效**：新增权限后需清理 Redis Shiro 授权缓存，属于运维必做步骤，已写入排障手册与提交门禁。
6. **对象存储许可**：选用 MinIO AGPLv3 社区版 `RELEASE.2025-04-22T22-12-26Z`，避免新版 AIStor 无许可证时 S3 操作返回 403；不切换平台底座 `uploadType`，只在商品业务中独立使用 MinIO。

## 七、部署与验收门禁

- 初始化：`scripts/init-db.bat` 导入 `sql/init.sql` + `sql/order-tables.sql`；`scripts/import-nacos-config.bat` 导入 `jeecg-dev.yaml`；`-Dfile.encoding=UTF-8` 统一编码；SQL 导入用原始字节 + `--default-character-set=utf8mb4`，切勿用 PowerShell 管道 `Get-Content | mysql`，中文会变成 `???`。
- 启动顺序：Nacos → System(7001) → Demo(7002) → Gateway(9999) → xxl-job-admin(9080) → MinIO(9000/9001，拓展) → 前端(3100)。
- 门禁：后端编译通过、业务模块单测 9/9、前端构建通过、`scripts/api-regression.ps1` 19/19 PASS；压测与故障注入按 `scripts/stress-test.ps1`、`scripts/fault-inject.ps1` 执行并留档。
- 详细接口见 `docs/API-CONTRACT.md`，逐步实现见 `docs/TASK-CARDS.md`，本地环境见 `docs/LOCAL-SETUP.md`，排障见 `docs/TROUBLESHOOTING.md`。
