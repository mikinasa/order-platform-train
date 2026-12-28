# 排障手册（现象 → 定位 → 修复与回滚）

所有排查先取响应头或异常返回体中的 `X-Trace-Id`，再按 traceId 串起网关、业务服务日志与中间件记录。

## 1. 下单返回 409「库存不足」

- 查：`ord_product.stock` 与 `ord_stock_log(biz_type='ORDER_DEDUCT')`；抢购模式还要查 Redis `ord:product:stock:{id}`
- 原因：MySQL 条件更新失败；或抢购时 Redis 库存已预扣但 MySQL 库存未同步
- 修复：检查 `tryPreDeductRedis` 失败补偿 `compensateRedisStock` 是否执行；必要时用 `ord_stock_log` 借贷平衡核对后校正 Redis 库存键
- 回滚：删除 `ord:product:stock:{id}` 让下次抢购从 MySQL 重建缓存

## 2. 下单成功但站内信未出现

- 查：`ord_message_log` 按 `order_no` 找不到对应记录 → 看 `status`
  - `PENDING`：MQ 发送失败或 confirm 超时 → 执行 `retryPendingMessageJob` 或 `POST /order/message/retry/{messageId}`
  - `SENT`：消费端失败入死信 → 查 `order.dlx.queue` 与业务日志 `[MQ] order event consumed`
  - `CONSUMED`：`sys_announcement` 与 `sys_announcement_send` 是否有记录
- 修复：确认 RabbitMQ 与 `Jackson2JsonMessageConverter` 配置；重复投递不会重复发站内信（`message_id` 唯一键幂等）

## 3. 新增接口返回 510 无权限

- 查：`sys_permission` 是否有对应 `perms`、`sys_role_permission` 是否授权、Redis `shiro:cache:org.jeecg.config.shiro.ShiroRealm.authorizationCache:*`
- 修复：补权限 SQL 后清理 Redis Shiro 授权缓存，重新登录；前端同步 `v-auth`

## 4. 日终对账出现 DIFF

- 查：`ord_reconcile_record.diff_amount`；对比 `ord_order_item`（有效订单明细）与 `ord_stock_log` 中 `ORDER_DEDUCT` 的金额合计
- 常见原因：存在未回滚的取消订单、库存手工调整未写流水、或跨日订单时间边界
- 修复：补齐库存流水或修正 `order_amount` 统计口径，重跑 `dailyReconcileJob`（按 `biz_date` 唯一键幂等 upsert）

## 5. 超时订单未自动关闭

- 查：xxl-job 控制台 `closeTimeoutOrderJob` 执行日志、`ord_order.status='CREATED'` 且 `create_time` 超过 30 分钟
- 修复：确认 xxl-job-admin `http://localhost:9080/` 在线、执行器 `jeecg-demo` 自动注册成功、任务 101 为启动状态；参数可传分钟数手工触发

## 6. 低库存告警未触发或刷屏

- 查：`ord_product.stock < warning_stock`、Redis `ord:stock:alert:{productId}`、`sys_announcement` 标题「低库存预警」
- 修复：任务 104 `stockAlertJob` 需为启动状态；Redis SETNX 保证 1 小时内去重，排障后可删除该键立即重发

## 7. 网关 404 / 503

- 查：`sys_gateway_route`、Redis `sys:cache:cloud:gateway_routes`、Nacos 服务列表
- 修复：严格按 System(7001) → Demo(7002) → Gateway(9999) 顺序启动；Gateway 早于 System 会 404，早于 Demo 注册完成会 503

## 商品图片上传失败（MinIO）

- 现象：上传接口返回「图片上传失败」或前端图片不显示。
- 排查顺序：
  1. 确认 `scripts\start-minio.bat` 已启动，`http://localhost:9000/minio/health/live` 返回 200，控制台 `http://localhost:9001` 可登录。
  2. 确认 Nacos `jeecg-dev.yaml` 的 `minio.endpoint/access-key/secret-key/bucket` 与启动账号一致（默认 `minioadmin / minioadmin123`，桶 `order-product`）。
  3. 查看 Demo 启动日志中 `MinIO bucket ready` 或 `MinIO bucket init skipped`；若跳过，多为 MinIO 晚于 Demo 启动，重启 Demo 即可建桶。
  4. 检查文件类型是否为 `image/*` 且不超过 5MB；检查 `ord_product.image_url` 是否已写入，直接浏览器打开该 URL 验证桶只读策略。
  5. 若使用新版 AIStor 二进制出现 `license is not installed`，改用 `RELEASE.2025-04-22T22-12-26Z` AGPLv3 社区版或申请免费许可证。
