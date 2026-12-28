# 实训业务接口契约（main 基座版 · 12 天实训）

所有接口经网关 `http://localhost:9999` 转发，需携带 `X-Access-Token`。统一返回体为 `Result`。
权限编码通过 `@RequiresPermissions` 校验，对应 `sys_permission.perms`。

## 基座已实现接口

| 方法 | 路径 | 权限编码 | 说明 |
| --- | --- | --- | --- |
| GET | `/order/product/list?pageNo=1&pageSize=10&name=` | `order:product:list` | 商品分页查询 |
| GET | `/order/product/queryById/{id}` | `order:product:detail` | 商品详情（Day2 接入 Redis 缓存） |
| POST | `/order/product/add` | `order:product:add` | 新增商品 |
| PUT | `/order/product/edit` | `order:product:edit` | 编辑商品（Day2 写后清缓存） |
| DELETE | `/order/product/delete/{id}` | `order:product:delete` | 删除商品 |
| GET | `/order/order/list?pageNo=1&pageSize=10` | `order:order:list` | 订单分页（Day5 扩展筛选） |
| GET | `/order/order/queryById/{id}` | `order:order:detail` | 订单详情 |
| POST | `/order/order/create` | `order:order:create` | 创建订单（requestId 幂等 + MySQL 条件扣库存 + MQ 发布） |

创建订单请求体：`{ "productId": "100001", "quantity": 1, "requestId": "前端生成的UUID" }`

## 学员按 12 天任务卡需要补齐的接口（对照 `prd` 分支）

| 方法 | 路径 | 权限编码 | 任务 |
| --- | --- | --- | --- |
| GET | `/order/product/cache/stats` | `order:product:cacheStats` | Day2 缓存命中率统计 |
| POST | `/order/order/flash` | `order:order:flash` | Day2 Redis + Lua 原子预扣库存 |
| GET | `/order/order/items/{orderNo}` | `order:order:detail` | Day3 订单明细 |
| POST | `/order/order/pay/{orderNo}` | `order:order:pay` | Day3 状态机 CREATED → PAID |
| POST | `/order/order/ship/{orderNo}` | `order:order:ship` | Day3 发货 PAID → SHIPPED |
| POST | `/order/order/complete/{orderNo}` | `order:order:complete` | Day3 完成 SHIPPED → COMPLETED |
| POST | `/order/order/cancel/{orderNo}` | `order:order:cancel` | Day3 取消并回滚库存、写 `ord_stock_log` |
| GET | `/order/order/traces/{orderNo}` | `order:order:traces` | Day3 状态流转轨迹 |
| GET | `/order/stock/log/list` | `order:stock:list` | Day4 库存流水查询 |
| GET | `/order/order/export` | `order:order:export` | Day5 导出 UTF-8 BOM CSV |
| GET | `/order/message/list` | `order:message:list` | Day6 本地消息表运维列表 |
| POST | `/order/message/retry/{messageId}` | `order:message:retry` | Day6 单条消息补偿重投 |
| POST | `/order/order/dlq/retry?max=10` | `order:order:dlqRetry` | Day6 死信与本地消息表补偿 |
| GET | `/order/reconcile/list` | `order:reconcile:list` | Day7 对账记录（含差额与 `DIFF` 标记） |
| POST | `/order/product/uploadImage`（multipart：`productId`、`file`） | `order:product:uploadImage` | 拓展：MinIO 商品图片上传与旧对象清理 |

新增接口须同步更新本文件与 `sys_permission`，并为新角色授权；加完权限后清 Redis `shiro:cache:*authorizationCache*`。
完整基线契约（含 4 个 xxl-job 任务与工程脚本）见 `prd` 分支的 `docs/API-CONTRACT.md`。
