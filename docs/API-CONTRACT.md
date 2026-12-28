# 实训业务接口契约（生产级基线 v2）

所有接口经网关 `http://localhost:9999` 转发，需携带 JeecgBoot 登录后的 `X-Access-Token` 请求头。
统一返回体为 JeecgBoot `Result`：`{ "success": true, "code": 200, "message": "OK", "result": ... }`。
权限编码通过 Shiro `@RequiresPermissions` 校验，对应 `sys_permission.perms`。
每个响应均带 `X-Trace-Id` 请求头，后端日志通过 MDC 输出 `traceId`，便于一次请求的端到端排障。

## 商品服务（`jeecg-demo` 业务服务）

| 方法 | 路径 | 权限编码 | 说明 |
| --- | --- | --- | --- |
| GET | `/order/product/list?pageNo=1&pageSize=10&name=` | `order:product:list` | 商品分页查询 |
| GET | `/order/product/queryById/{id}` | `order:product:detail` | 商品详情（Redis 缓存 + TTL 抖动 + 空值防穿透 + 互斥锁防击穿） |
| POST | `/order/product/add` | `order:product:add` | 新增商品（记录 `@AutoLog`） |
| PUT | `/order/product/edit` | `order:product:edit` | 编辑商品，写后删除详情与库存缓存 |
| DELETE | `/order/product/delete/{id}` | `order:product:delete` | 逻辑删除商品并清缓存 |

## 订单服务（`jeecg-demo` 业务服务）

| 方法 | 路径 | 权限编码 | 说明 |
| --- | --- | --- | --- |
| GET | `/order/order/list?pageNo=1&pageSize=10` | `order:order:list` | 订单分页 |
| GET | `/order/order/queryById/{id}` | `order:order:detail` | 订单主表详情 |
| GET | `/order/order/items/{orderNo}` | `order:order:detail` | 订单明细（商品名、单价、数量） |
| POST | `/order/order/create` | `order:order:create` | 创建订单：requestId 幂等 + MySQL 条件扣库存 + 本地消息表（`@AutoLog`） |
| POST | `/order/order/flash` | `order:order:flash` | 抢购下单：Redis + Lua 原子预扣库存 + MySQL 落库 + 失败补偿（`@AutoLog`） |
| POST | `/order/order/pay/{orderNo}` | `order:order:pay` | 模拟支付：状态机 CREATED → PAID |
| POST | `/order/order/cancel/{orderNo}` | `order:order:cancel` | 取消订单：状态机校验 + 回滚库存 + 写 `ord_stock_log` |
| POST | `/order/order/dlq/retry?max=10` | `order:order:dlqRetry` | 死信队列重投 + 本地消息表 `PENDING` 重发 |

创建/抢购订单请求体：

```json
{ "productId": "100001", "quantity": 1, "requestId": "前端生成的UUID" }
```

幂等与消息一致性约定：

- 同一 `requestId` 30 秒内重复提交返回 `409 重复请求，请勿重复提交`
- 下单事务内插入 `ord_message_log`（`status=PENDING`，`payload` 为事件 JSON），事务提交后发布 MQ，Broker confirm 成功后改为 `SENT`，消费端事务内写站内信并改为 `CONSUMED`
- 发布失败保留 `PENDING`，由 `retryPendingMessageJob` 或 `/order/order/dlq/retry` 补偿重投
- 消费异常 `basicNack` 至 `order.dlx.queue`，消费端依赖 `message_id` 唯一键幂等

## xxl-job 任务处理器（均已实现并入库）

| JobHandler | CRON | 说明 |
| --- | --- | --- |
| `closeTimeoutOrderJob` | `0 0/5 * * * ?` | 扫描 30 分钟前仍为 CREATED 的订单，关单并回滚库存 + 库存流水 |
| `dailyReconcileJob` | `0 0 2 * * ?` | 按 `biz_date` 聚合订单写入 `ord_reconcile_record`，唯一键 upsert 幂等 |
| `retryPendingMessageJob` | `0 0/2 * * * ?` | 扫描本地消息表 `PENDING` 记录，按 payload 补偿重发 |

## 扩展约定

- 新增接口须同步更新本文件与 `sys_permission` 菜单权限记录，并为新角色授权
- 所有写操作必须考虑幂等、事务边界与缓存一致性
- 网关路由来自 `sys_gateway_route`（System 启动写入 Redis `sys:cache:cloud:gateway_routes`，Gateway 加载）；`jeecg-gateway-router.json` 为备用样例
- 前端对应页面位于 `jeecgboot-vue3/src/views/order/`（`OrdProductList.vue`、`OrdOrderList.vue`、`order.api.ts`）
