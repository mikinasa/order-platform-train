# 订单履约实训接口契约（prd 生产级基线 v3；extend 方案A v4）

所有业务接口经网关 `/jeecgboot` 代理转发，请求头携带 `X-Access-Token`；响应头与异常响应体均带 `X-Trace-Id`。

## 商品服务

| 方法 | 路径 | 权限编码 | 说明 |
| --- | --- | --- | --- |
| GET | `/order/product/list?pageNo=1&pageSize=10&name=` | `order:product:list` | 商品分页查询 |
| GET | `/order/product/queryById/{id}` | `order:product:detail` | 商品详情（Redis 缓存 + TTL 抖动 + 空值防穿透 + 互斥锁防击穿 + 命中率计数） |
| GET | `/order/product/cache/stats`（后端保留，页面与角色权限已隐藏） | `order:product:cacheStats` | 返回 `hitCount` / `missCount` / `hitRate`，仅运维排查使用 |
| POST | `/order/product/uploadImage`（multipart：`productId`、`file`） | `order:product:uploadImage` | 上传图片到 MinIO，更新 `ord_product.image_url` 并清理旧对象 |
| POST | `/order/product/add` | `order:product:add` | 新增商品（支持 `warningStock` 低库存预警阈值）；未传 `id` 时后端生成 UUID 并返回 `OrdProduct` 对象，供新增弹窗保存后立即上传 MinIO 图片 |
| PUT | `/order/product/edit` | `order:product:edit` | 编辑商品，写后删除详情与库存缓存 |
| DELETE | `/order/product/delete/{id}` | `order:product:delete` | 逻辑删除商品并清缓存 |

## 订单服务

| 方法 | 路径 | 权限编码 | 说明 |
| --- | --- | --- | --- |
| GET | `/order/order/list?pageNo=1&pageSize=10&status=&orderNo=&userId=&createTimeStart=&createTimeEnd=` | `order:order:list` | 订单分页与多条件筛选 |
| GET | `/order/order/export?status=&createTimeStart=&createTimeEnd=&limit=5000` | `order:order:export` | 导出 UTF-8 BOM CSV，字段转义，最多 5000 行 |
| GET | `/order/order/queryById/{id}` | `order:order:detail` | 订单主表详情 |
| GET | `/order/order/items/{orderNo}` | `order:order:detail` | 订单明细 |
| GET | `/order/order/traces/{orderNo}` | `order:order:traces` | 状态流转轨迹（from/to/operator/traceId） |
| POST | `/order/order/create` | `order:order:create` | 创建订单：requestId 幂等 + MySQL 条件扣库存 + 本地消息表 |
| POST | `/order/order/flash` | `order:order:flash` | 抢购下单：Redis + Lua 原子预扣 + MySQL 落库 + 失败补偿 |
| POST | `/order/order/pay/{orderNo}` | `order:order:pay` | 模拟支付 `CREATED → PAID` |
| POST | `/order/order/ship/{orderNo}` | `order:order:ship` | 发货 `PAID → SHIPPED` |
| POST | `/order/order/complete/{orderNo}` | `order:order:complete` | 完成 `SHIPPED → COMPLETED` |
| POST | `/order/order/cancel/{orderNo}` | `order:order:cancel` | 取消并回滚库存 + `ord_stock_log` |
| POST | `/order/order/dlq/retry?max=10` | `order:order:dlqRetry` | 死信队列重投 + 本地消息表 `PENDING` 重发 |
| POST | `/order/order/createBatch` | `order:order:createBatch` | **extend**：多明细批量下单（地址快照 + 优惠券 + 多SKU事务），`@RateLimit(order_batch, 30/60s)` |
创建/抢购订单请求体（`@Valid` 校验）：

```json
{ "productId": "100001", "quantity": 1, "requestId": "前端生成的UUID" }
```

批量下单请求体（`extend`）：

```json
{
  "addressId": "addr-default-admin",
  "couponId": "cu-admin-100-20",
  "requestId": "前端生成的UUID",
  "items": [{ "productId": "100001", "quantity": 2 }, { "productId": "100002", "quantity": 1 }]
}
```

响应返回 `orderNo`；事务内合并同 SKU、逐 SKU 条件扣库存并写多条 `ord_order_item` / `ord_stock_log`，核销优惠券，清理已结算购物车商品，写 `ord_message_log(PENDING)` 与 `ord_audit_log`。

## 库存 / 对账 / 消息运维

| 方法 | 路径 | 权限编码 | 说明 |
| --- | --- | --- | --- |
| GET | `/order/stock/log/list?productId=&bizType=&bizNo=` | `order:stock:list` | 库存流水（ORDER_DEDUCT / ORDER_ROLLBACK / ORDER_TIMEOUT） |
| GET | `/order/reconcile/list?status=` | `order:reconcile:list` | 对账记录（`orderAmount` / `stockAmount` / `diffAmount` / `SUCCESS|DIFF`） |
| GET | `/order/message/list?status=&messageId=` | `order:message:list` | 本地消息表查询（PENDING / SENT / CONSUMED + retryCount） |
| POST | `/order/message/retry/{messageId}` | `order:message:retry` | 按 messageId 单条补偿重投 |

## 方案 A 扩展接口（仅 `extend` 分支）

| 方法 | 路径 | 权限编码 | 说明 |
| --- | --- | --- | --- |
| GET | `/order/address/list?pageNo=1&pageSize=10` | `order:address:list` | 收货地址分页 |
| POST | `/order/address/add` | `order:address:add` | 新增收货地址 |
| PUT | `/order/address/edit` | `order:address:edit` | 修改收货地址 |
| DELETE | `/order/address/delete/{id}` | `order:address:delete` | 删除收货地址 |
| GET | `/order/cart/list?pageNo=1&pageSize=10` | `order:cart:list` | 购物车分页（`selected=1` 表示勾选结算） |
| POST | `/order/cart/add?productId=&quantity=` | `order:cart:add` | 加入购物车，同商品自动累加 |
| PUT | `/order/cart/edit` | `order:cart:edit` | 修改数量或勾选状态 |
| DELETE | `/order/cart/delete/{id}` | `order:cart:delete` | 移除单个购物车项 |
| DELETE | `/order/cart/clear` | `order:cart:delete` | 清空当前用户购物车 |
| GET | `/order/coupon/list` | `order:coupon:list` | 全部优惠券模板（`FIXED` / `PERCENT`，含停用券，按状态与门槛排序；由前端按角色控制领取或上下架按钮） |
| GET | `/order/coupon/my?status=UNUSED` | `order:coupon:list` | 我的优惠券（含编码、门槛、优惠额） |
| POST | `/order/coupon/claim/{couponId}` | `order:coupon:claim` | 领取优惠券（仅启用券），`@RateLimit(coupon_claim, 20/60s)` |
| PUT | `/order/coupon/status/{couponId}?status=0` 或 `?status=1` | `order:coupon:edit` | 启用/停用优惠券，兼容 query 参数与 JSON body，写 `ord_audit_log` |
| GET | `/order/refund/list?pageNo=1&pageSize=10&orderNo=&status=` | `order:refund:list` | 售后退款单分页 |
| POST | `/order/refund/apply` | `order:refund:apply` | 申请整单或部分商品退款，订单进入 `REFUNDING` |
| POST | `/order/refund/audit` | `order:refund:audit` | 审核通过回滚库存与优惠券并置 `REFUNDED`，驳回恢复订单原状态 |
| GET | `/order/audit/list?pageNo=1&pageSize=10&bizType=&bizNo=&operator=` | `order:audit:list` | 业务审计日志查询（手机号与地址写前脱敏） |

退款申请体：`{ "orderNo": "ORD...", "productId": "可选", "quantity": 1, "reason": "..." }`；审核体：`{ "refundNo": "RF...", "approve": true, "reason": "..." }`。

`extend` 新增订单状态：`REFUNDING`（退款处理中）、`REFUNDED`（已退款）；`OrderStatus.canTransition()` 统一校验，所有状态流转写 `ord_order_status_log`。

Redis Lua 原子接口限流：`@RateLimit(key, limit, window)`，超限返回 HTTP 429 / `code=429` 并写 `RATE_LIMIT_REJECT` 审计；保护接口包括 `/order/order/create`（60/60s）、`/order/order/flash`（30/60s）、`/order/order/createBatch`（30/60s）、`/order/coupon/claim/{couponId}`（20/60s）。

## 一致性与异常约定

- 同一 `requestId` 30 秒内重复提交返回 `409`；非法状态流转返回 `409`，参数校验失败返回 `400`
- 下单事务内插入 `ord_message_log(PENDING, payload)`，`afterCommit` 发布 MQ，Broker confirm 后改为 `SENT`，消费端事务内写站内信并改为 `CONSUMED`
- 发布失败保留 `PENDING`，由 `retryPendingMessageJob`、`/order/order/dlq/retry` 或 `/order/message/retry/{messageId}` 补偿
- 消费异常 `basicNack` 至 `order.dlx.queue`，消费端依赖 `message_id` 唯一键幂等
- 业务异常经 `OrderExceptionAdvice` 返回错误码、消息与 `(traceId=...)`

## xxl-job 任务处理器（均已实现并入库）

| JobHandler | CRON | 说明 |
| --- | --- | --- |
| `closeTimeoutOrderJob` | `0 0/5 * * * ?` | 扫描 30 分钟前 CREATED 订单，关单并回滚库存 + 流水 + 轨迹 |
| `dailyReconcileJob` | `0 0 2 * * ?` | 按 `biz_date` 聚合对比订单明细金额与库存扣减金额，标记 `SUCCESS/DIFF`，幂等 upsert |
| `retryPendingMessageJob` | `0 0/2 * * * ?` | 扫描本地消息表 `PENDING` 记录，按 payload 补偿重发 |
| `stockAlertJob` | `0 0/10 * * * ?` | 巡检 `stock < warning_stock`，Redis SETNX 1 小时去重写低库存站内信告警 |

## 工程脚本

- `scripts/api-regression.ps1`：全链路接口回归与 traceId 清单
- `scripts/stress-test.ps1`：并发梯度压测，输出 `_runtime/stress-report.csv`
- `scripts/fault-inject.ps1`：PENDING 消息 / 超时订单 / 低库存 / 死信消息造数
- `scripts/extend-regression.ps1`（`extend` 分支）：方案 A 19 项端到端回归（地址快照、购物车与批量下单、优惠券核销与回退、退款审核、限流与脱敏审计）
- `scripts/flowable-regression.ps1`（`extend` 分支）：Flowable 分级审批 16 项回归（一级/二级/三级路径、驳回恢复订单、历史轨迹）
## Flowable 退款审批流（仅 extend 分支）

| 方法 | 路径 | 权限编码 | 说明 |
| --- | --- | --- | --- |
| GET | `/order/refund/process/definition` | `order:refund:list` | 流程定义部署状态与版本（key=`refundApproval`） |
| POST | `/order/refund/process/start` | `order:refund:apply` | 启动退款审批流（body: `{refundNo}`），申请退款时自动触发 |
| GET | `/order/refund/tasks?assignee=` | `order:refund:task:list` | 待办审批任务列表（`assignee` 为空返回全部） |
| POST | `/order/refund/tasks/complete` | `order:refund:task:complete` | 审批通过/驳回（body: `{taskId, approve, comment}`） |
| GET | `/order/refund/process/status?refundNo=` | `order:refund:list` | 流程实例状态、当前活动节点与历史审批轨迹 |

分级规则（BPMN 排他网关）：金额 ≤ 200 客服初审通过即结束；200 < 金额 ≤ 1000 需客服 + 主管；金额 > 1000 需客服 + 主管 + 财务。任一节点驳回直接结束并恢复订单原状态；全部通过后调用 `auditRefund` 回滚库存与优惠券。审批接口在多节点流转时返回 `NEXT:<taskDefinitionKey>`（如 `NEXT:manager_review`），流程结束返回 `APPROVED` 或 `REJECTED`。`POST /order/refund/audit` 保留管理员直审，会先终止未结束流程实例避免悬挂任务。

首次初始化需导入 `sql/flowable-schema.sql`（39 张 `ACT_*` 表，版本 `8.0.0.0`），`scripts/init-db.bat` 已包含该步骤；流程定义 `processes/refund-approval.bpmn20.xml` 在首次启动或定义缺失时由 `RefundWorkflowService.deployIfMissing()` 自动补部署。
