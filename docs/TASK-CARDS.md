# 12 天生产级基线 + 迭代需求任务卡

> 学员从 `main` 基座切出 `dev/<姓名>` 分支按卡开发；完整参考实现在 `prd` 分支，按 `docs/BRANCH-GUIDE.md` 对照学习，禁止直接合入 `main`。

培训目标不是「会点页面」，而是按真实项目方式交付：开箱即用的平台底座与业务骨架已就位，学员在基线上按迭代需求增量开发，每轮都必须过 **编译 → 单测 → 本地联调 → 可观测验收 → Code Review/PR** 五道门禁。

## 工程门禁（每天都要执行）

1. 代码从 `main` 拉个人分支 `dev/<姓名>`，每次提交写清变更点与回滚方式
2. `mvn -DskipTests compile` 与 `pnpm -C jeecgboot-vue3 build` 必须通过；`mvn -pl jeecg-boot-module/jeecg-module-order -am -DskipTests=false test` 必须通过
3. 新增接口同步更新 `docs/API-CONTRACT.md` 与 `sys_permission`；按钮权限用 `@RequiresPermissions` + `v-auth` 双向校验；新权限入库后清 Redis `shiro:cache:*authorizationCache*`
4. 每次请求记录响应头 `X-Trace-Id`，排障时以 traceId 串起网关 / 业务 / 中间件日志
5. 每个迭代结束产出「验收证据」：接口返回、数据库记录、MQ/Redis/xxl-job 后台截图或日志片段，不接受口头「我测过了」

## Day 1 · 基线接管与环境交付

- 按 `docs/LOCAL-SETUP.md` 从零跑通 MySQL / Redis / RabbitMQ / Nacos 3.2.2 / xxl-job-admin / 三个后端服务 / 前端
- 阅读 `main` 基线：`OrdProductServiceImpl`、`OrdOrderServiceImpl`、`OrderEventPublisher`、`OrderEventConsumer`、`OrderJobHandler`，理解 `ord_*` 七张业务表
- 用 `admin/admin123` 登录，验证菜单与按钮权限；观察登录验证码、AES 密码加密与网关动态路由链路
- **验收**：创建订单 → `ord_message_log` 由 `PENDING` 变 `CONSUMED` → `sys_announcement` 出现站内信；说明一次下单涉及哪些表与中间件

## Day 2 · 迭代一：商品缓存、命中率与并发预扣库存

- 需求：给商品详情加 Redis 缓存（TTL 随机抖动、空值防穿透、互斥锁防击穿、写后删缓存）与命中率计数（后端留存、页面隐藏）；抢购场景用 Redis + Lua 原子预扣库存，失败补偿回滚
- 实现：`OrdProductServiceImpl.getDetailCached` / `getCacheStats` / `tryPreDeductRedis` / `compensateRedisStock`，`OrdOrderServiceImpl.flashOrder`，接口 `POST /order/order/flash`（`GET /order/product/cache/stats` 仅后端保留）
- 质量：单测覆盖缓存穿透、击穿、写后删缓存、Lua 返回 -1/-2
- **验收**：压测 50 并发抢购同一 SKU，库存不为负、`ord_stock_log` 借贷平衡；给出优化前后 QPS / 平均 RT

## Day 3 · 迭代二：订单履约状态机与状态轨迹

- 需求：补齐 `CREATED → PAID → SHIPPED → COMPLETED` 与取消链路，非法流转返回 409；每次状态变更记录操作人、前后状态与 traceId
- 实现：`OrderStatus.canTransition()`、`OrdOrderServiceImpl.transitionStatus()` 写 `ord_order_status_log`、`/order/order/ship`、`/order/order/complete`、`/order/order/traces/{orderNo}`
- 质量：单测覆盖全组合非法流转、并发重复支付、终态再取消
- **验收**：支付 → 发货 → 完成全链路成功；重复支付返回 409；`ord_order_status_log` 至少 3 条且 `traceId` 与接口响应头一致

## Day 4 · 迭代三：库存流水、低库存告警与预警阈值

- 需求：库存每次扣减/回滚必须落 `ord_stock_log`；商品可配置 `warning_stock`；低库存商品巡检并写站内信告警
- 实现：`GET /order/stock/log/list` 与前端库存流水页；xxl-job `stockAlertJob`（Redis SETNX 1 小时去重告警）；`ord_product.warning_stock`
- **验收**：下单 → 取消后 `ord_stock_log` 出现 `ORDER_DEDUCT` 与 `ORDER_ROLLBACK` 且借贷平衡；触发 `stockAlertJob` 后 `sys_announcement` 出现「低库存预警」，1 小时内重复触发不刷屏

## Day 5 · 迭代四：订单筛选、CSV 导出与权限细化

- 需求：订单列表按状态、订单号、用户、创建时间范围筛选；导出 CSV（UTF-8 BOM、字段转义、条数上限 5000），新增 `order:order:export` 权限
- 实现：`OrdOrderController.list` / `export` 复用 `buildQuery`，`@AutoLog` 记录导出操作，前端筛选表单与导出按钮
- **验收**：`status=COMPLETED` 筛选结果全部为已完成；导出 CSV 包含目标订单号且中文不乱码；订单客服可见导出按钮、商品管理员不可见

## Day 6 · 迭代五：RabbitMQ 可靠消息与消息运维台

- 需求：证明「业务事务成功但 MQ 不可用」时订单不丢、消息可补偿；消费端幂等、异常入死信队列
- 实现：Confirm/Return 回调、`ord_message_log` 本地消息表 `PENDING → SENT → CONSUMED`、`payload` 补偿重投、`/order/message/list`、`/order/message/retry/{messageId}`、前端消息运维页
- **验收**：正常链路 `CONSUMED` + 站内信；注入 PENDING 消息后手工重投成功；重复投递不产生重复站内信

## Day 7 · 迭代六：xxl-job 定时任务、对账差异与故障造数

- 需求：超时关单回滚库存、日终对账比对「订单明细金额合计」与「扣减库存流水金额合计」并标记 `DIFF`、本地消息表待发重投、低库存巡检
- 实现：`closeTimeoutOrderJob`、`dailyReconcileJob`（`ord_reconcile_record` 按 `biz_date` 唯一键幂等 upsert）、`retryPendingMessageJob`、`stockAlertJob`；前端对账记录页
- **验收**：`powershell -File scripts/fault-inject.ps1 -Mode all` 造数后，在 xxl-job 控制台手动触发 4 个任务，核对关单回滚、`DIFF` 标记、PENDING 重发与低库存告警

## Day 8 · 迭代七：异常契约与接口自动化回归

- 需求：统一业务错误码与异常响应体（带 traceId）、`@Valid` 参数校验，把核心链路固化为可重复执行的回归脚本
- 实现：`OrderExceptionAdvice` + `CreateOrderRequest` 校验注解 + `scripts/api-regression.ps1`
- **验收**：一条命令跑完登录、下单、幂等、支付、发货、完成、轨迹、流水、消息、缓存键校验、CSV 导出、抢购取消，全部 PASS 并输出 traceId 清单

## Day 9 · 迭代八：性能基线与容量评估

- 需求：建立 `flash` / `create` / `queryById` 的压测基线，找瓶颈并给出量化优化方案
- 手段：`scripts/stress-test.ps1` 并发梯度 10 / 50 / 100 / 200，记录成功数、失败数、平均 RT、P95、估算 QPS
- **验收**：产出压测报告（指标对比表、瓶颈定位、Lua 预扣 vs MySQL 条件更新对比、可复现脚本），库存不为负且 `ord_stock_log` 借贷平衡

## Day 10 · 迭代九：可观测性与故障复盘

- 需求：串联 `X-Trace-Id` 与异常返回体，为库存不足、MQ nack、消费入死信、任务失败建立排障手册
- 实现：MDC 过滤器 + `OrderExceptionAdvice` + `docs/TROUBLESHOOTING.md` + `scripts/fault-inject.ps1`
- **验收**：注入典型故障后，各组在 15 分钟内按「现象 → 查哪张表/队列/日志 → 修复与回滚」手册定位根因，演练记录可复现

## Day 11 · 迭代十：代码评审与重构周（PR 形式）

- 需求：以 PR 形式提交一个真实增量需求——**按商品类目配置超时关单分钟数**（`ord_product.category` 维度覆盖全局 30 分钟默认策略），并补单元测试
- 互评清单：事务边界、幂等键设计、缓存一致性、异常处理、日志脱敏、SQL 注入、权限遗漏、测试覆盖率
- **验收**：至少 2 条有实质内容的 Review 评论并被修复；CI 门禁（编译 + 单测 + 前端构建）全绿；PR 说明含回滚方案

## 拓展任务（加分）· MinIO 商品图片上传

- 需求：为商品增加图片上传与展示，图片存 MinIO 对象存储而非本地磁盘；限制图片格式与 5MB 大小，替换/删除商品时清理旧对象
- 实现：`minio` 配置与 `MinioService`、`ord_product.image_url`、`POST /order/product/uploadImage`（`order:product:uploadImage`）、前端图片列与上传按钮；按 `scripts/start-minio.bat` 启动 MinIO（9000 API / 9001 控制台）
- **验收**：上传后 `ord_product.image_url` 写入 MinIO 访问地址且列表显示缩略图；直接访问该 URL 可读取图片；上传非图片或超过 5MB 返回 400；替换图片后旧对象被清理

## Day 12 · 交付验收与答辩

- 整理从零部署文档、接口契约、架构图、压测报告、回归脚本、故障演练记录、PR 记录
- 在干净数据库按 `scripts/init-db.bat` 重建环境，完整演示：下单 → 抢购 → 支付 → 发货 → 完成 → 取消 → 超时关单 → 对账 → 死信重投 → 低库存告警
- 答辩按「为什么用这个中间件 / 如何保证一致性 / 出过什么故障怎么修 / 量化结果」四问回答
- **验收**：演示一次通过；简历项目描述能讲清个人负责模块、技术决策与量化成果

## 拓展迭代（extend 分支）· 方案 A：真实电商交易闭环

> `extend` 基于 `prd`，面向已完成 12 天基线的学员或进阶实训，业务模型从「单 SKU 下单」升级为「购物车 + 多明细 + 营销 + 售后 + 风控审计」。对照实现见 `origin/extend`，新增 6 张业务表、15 条权限、5 个前端页面与 4 个单测。

### A1 · 收货地址与订单快照

- 需求：维护收货地址（含默认地址）；下单瞬间把 `receiver / phone / address` 写入 `ord_order`，后续地址变更不影响历史订单
- 实现：`ord_address`、`OrdAddressController`、`/order/address/*`、`OrdOrder` 快照字段、`OrdAddressList.vue`
- **验收**：改地址后旧订单快照保持不变；批量下单返回的订单详情含收货人快照

### A2 · 购物车与多明细批量下单

- 需求：同商品加入购物车自动累加，支持勾选、改数量、清空；把勾选商品一次提交为一张含多条明细的订单
- 实现：`ord_cart`（`uk_user_product`）、`OrdCartController`、`POST /order/order/createBatch`、`createBatch()` 合并同 SKU + 逐 SKU MySQL 条件扣库存 + 多条 `ord_order_item` / `ord_stock_log` + 清理已结算购物车 + 本地消息表 + 业务审计、`OrdCartList.vue` 与订单页「购物车批量结算」
- **验收**：多 SKU 下单成功，明细数量与库存流水条数一致；库存不足时整单事务回滚；相同 `requestId` 重复提交幂等返回同一订单号

### A3 · 金额拆分与优惠券

- 需求：订单区分 `goods_amount / discount_amount / total_amount`；支持满减 `FIXED` 与折扣封顶 `PERCENT` 两类优惠券，领取后使用，取消/超时/整单退款时回退
- 实现：`ord_coupon`、`ord_coupon_user`、`OrdCouponService`（`calcDiscount` / `claim` / `apply` / `releaseByOrderNo`）、`OrdCouponController`、订单页金额预览、`OrdCouponList.vue`
- **验收**：满 100 减 20、满 90 享 9 折封顶 50 计算正确；不满足门槛不可用；取消订单后用户优惠券恢复 `UNUSED`

### A4 · 退款售后状态机

- 需求：已支付/已发货/已完成订单可申请整单或部分商品退款；审核通过回滚库存与优惠券，驳回恢复订单原状态
- 实现：`ord_refund`、`OrderStatus.REFUNDING / REFUNDED / canRefund()`、`OrdOrderServiceImpl.applyRefund()` / `auditRefund()`、`OrdRefundController`、`OrdRefundList.vue`
- **验收**：申请退款后订单进入 `REFUNDING`；审核通过库存回滚且 `ord_stock_log` 记 `ORDER_ROLLBACK`；驳回后状态按轨迹恢复；终态订单不允许再次申请

### A5 · Redis 限流与业务审计

- 需求：保护下单、抢购、批量下单、领券接口防刷；所有关键业务动作落审计并脱敏手机号/地址
- 实现：`@RateLimit` + `RateLimitAspect`（Redis Lua 原子 `INCR/EXPIRE`）、`OrderAuditService`（正则脱敏 + `trace_id`）、`ord_audit_log`、`OrdAuditController`、`OrdAuditList.vue`
- **验收**：超过阈值返回 429 且 `ord_audit_log` 出现 `RATE_LIMIT_REJECT`；审计详情中手机号呈 `138****5678` 形式，无明文手机号

### A6 · Flowable 审批流（分级退款审批）

- 需求：退款审批从单步人工裁决升级为可配置 BPMN 分级流程，金额 ≤ 200 客服初审通过即结束；200 < 金额 ≤ 1000 增加主管审批；金额 > 1000 增加财务审批；任一节点驳回直接结束
- 实现：`flowable-spring-boot-starter-process 8.0.0`（适配 Spring Boot 4.1）、`processes/refund-approval.bpmn20.xml`、`RefundWorkflowService`、`OrdRefundFlowController`、`sql/flowable-schema.sql`（39 张 `ACT_*` 表）、`ord_refund.process_instance_id`、2 条审批权限、`OrdRefundList.vue` 待办审批与流程轨迹
- 一致性：申请退款自动启动流程；流程结束（通过/驳回）时联动 `auditRefund` 回滚库存与优惠券或恢复订单原状态；管理员直审先终止未结束流程实例，避免悬挂任务；流程定义缺失时自动补部署
- **验收**：跑 `scripts/flowable-regression.ps1` 全绿，分别验证一级/二级/三级审批路径，驳回后订单恢复 `PAID`，`ACT_HI_TASKINST` 留下完整审批轨迹
