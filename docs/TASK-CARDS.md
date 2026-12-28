# 2 周生产级基线 + 迭代需求任务卡

> 学员从 `main` 基座切出 `dev/<姓名>` 分支按卡开发；完整参考实现在 `prd` 分支，按 `docs/BRANCH-GUIDE.md` 对照学习，禁止直接合入 `main`。

培训目标不是「会点页面」，而是按真实项目方式交付：开箱即用的生产级基线已就位，学员在基线上按迭代需求增量开发，每轮都必须过 **编译 → 单测 → 本地联调 → 可观测验收 → Code Review/PR** 五道门禁。

## 工程门禁（每天都要执行）

1. 代码从 `main` 拉迭代分支 `feature/dayN-xxx`，每次提交写清变更点与回滚方式
2. `mvn -DskipTests compile` 与 `pnpm build` 必须通过；`mvn -pl jeecg-boot-module/jeecg-module-order -am -DskipTests=false test` 必须通过
3. 新增接口同步更新 `docs/API-CONTRACT.md` 与 `sys_permission`，按钮权限用 `@RequiresPermissions` + `v-auth` 双向校验
4. 每次请求记录响应头 `X-Trace-Id`，排障时以 traceId 串起网关 / 业务 / 中间件日志
5. 每个迭代结束产出「验收证据」：接口返回、数据库记录、MQ/Redis/xxl-job 后台截图或日志片段，不接受口头「我测过了」

## Day 1 · 基线接管与环境交付

- 按 `docs/LOCAL-SETUP.md` 从零跑通 MySQL / Redis / RabbitMQ / Nacos 3.2.2 / xxl-job-admin / 三个后端服务 / 前端
- 阅读现有基线：`OrdProductServiceImpl`、`OrdOrderServiceImpl`、`OrderEventPublisher`、`OrderEventConsumer`、`OrderJobHandler`、`OrderTraceFilter`
- 用 `admin/admin123`、`zhangsan`（商品管理员）、`ceshi`（订单客服）分别登录，验证菜单与按钮权限差异
- **验收**：创建订单 → `ord_message_log` 由 `PENDING` 变 `CONSUMED` → `sys_announcement` 出现站内信；说明 `X-Trace-Id` 在日志中的位置

## Day 2 · 迭代一：商品缓存与并发扣库存

- 需求：给商品详情加缓存命中率指标；编辑商品时同时清理详情与库存缓存；通过压测找出 `deductStockWithLog` 的行锁竞争
- 实现：缓存命中/未命中打点日志，补充 `ord_stock_log` 按 `biz_type` 与商品维度查询
- 质量：补充 `OrdProductServiceImpl` 单测（缓存穿透、击穿、写后删缓存、Lua 返回 -1/-2）
- **验收**：压测 50 并发抢购同一 SKU，库存不为负、`ord_stock_log` 借贷平衡；给出优化前后 QPS / 平均 RT

## Day 3 · 迭代二：订单状态机与履约流转

- 需求：补齐已支付 → 已发货 → 已完成接口，且只允许合法流转；取消已支付未发货订单要回滚库存并写流水
- 实现：扩展 `OrderStatus.canTransition()` 与 `OrdOrderServiceImpl.transitionStatus()`，前端订单列表加状态筛选与操作按钮
- 质量：单测覆盖所有非法流转组合（并发重复支付、终态再取消）
- **验收**：非法流转返回 409；重复点击支付只生效一次；每次状态变更都有 `AutoLog` 与 traceId

## Day 4 · 迭代三：可靠消息与故障注入

- 需求：证明「业务事务成功但 MQ 不可用」时订单不丢、消息可补偿
- 故障注入：临时关闭 RabbitMQ 或把 exchange 改错，下单后观察 `ord_message_log` 保持 `PENDING`；恢复后触发 `retryPendingMessageJob` 或 `/order/order/dlq/retry`
- 实现：消费端异常构造一条进入 `order.dlx.queue` 的消息，人工重投并验证不产生重复站内信
- **验收**：三条链路（正常、发布失败补偿、消费失败死信重投）各有完整日志与数据表证据

## Day 5 · 迭代四：定时任务与对账

- 需求：超时关单时间可配置；日终对账要对比「订单金额合计」与「库存流水金额合计」并标记差异
- 实现：改造 `closeTimeoutOrderJob` 与 `dailyReconcileJob`，补 `retryPendingMessageJob` 监控告警
- 验收方法：手工造 35 分钟前的 CREATED 订单与一条 PENDING 消息，在 xxl-job 控制台手动触发并查看执行日志
- **验收**：关单后库存回滚、流水有 `ORDER_TIMEOUT`；对账任务重跑结果幂等；告警可定位到具体订单号

## Day 6 · 迭代五：接口契约与自动化测试

- 需求：把核心下单/支付/取消/查询链路固化为可重复执行的接口自动化脚本（HTTP 客户端 + 登录取 token + 断言）
- 实现：统一 requestId 生成、断言状态码 / 幂等 / 数据库状态 / `ord_message_log` 终态
- 质量：每次迭代前跑回归套件，禁止以「手工点过」替代回归
- **验收**：一条命令跑完全链路用例，全部通过且输出 traceId 清单

## Day 7 · 迭代六：性能基线与容量评估

- 需求：建立下单/抢购/商品详情三接口的压测基线，找出瓶颈并给出优化方案
- 手段：控制并发梯度（10 / 50 / 100 / 200），记录 QPS、P95、错误率、MySQL 连接数、Redis 命中率、MQ 积压
- 优化点：Lua 预扣 vs MySQL 条件更新、索引 `idx_user_status`、连接池参数、批量落库
- **验收**：一页压测报告含指标对比表、瓶颈定位、可复现脚本

## Day 8 · 迭代七：代码评审与重构周（上）

- 以 PR 形式提交一个真实需求：订单列表按状态/时间范围筛选 + 导出 CSV + 权限控制
- 互评清单：事务边界、幂等、异常处理、日志脱敏、SQL 注入、权限遗漏、测试覆盖
- **验收**：至少 2 条有效 Review 评论并被修复；CI 门禁（编译 + 单测 + 前端构建）全绿

## Day 9 · 迭代八：可观测性与故障复盘

- 需求：把 `X-Trace-Id` 贯通到网关日志与异常返回体；为关键失败（库存不足、MQ nack、消费入死信、任务失败）建立排障手册
- 演练：注入一个典型故障（库存超卖 / 消息重复 / 任务未执行），各组按手册在 15 分钟内定位根因
- **验收**：排障手册含「现象 → 查哪张表/哪个队列/哪个日志 → 修复与回滚」；演练记录可复核

## Day 10 · 交付验收与面试答辩

- 整理从零部署文档、接口契约、架构图、压测报告、自动化测试脚本、PR 记录
- 在干净环境按文档重建数据库与中间件并完整演示「下单 → 抢购 → 支付 → 取消 → 超时关单 → 对账 → 死信重投」
- 答辩按「为什么用这个中间件 / 如何保证一致性 / 出过什么故障怎么修 / 量化结果」回答
- **验收**：演示一次通过；简历项目描述能说清个人负责模块、技术决策与量化成果

## Day 3 · 迭代二：订单履约状态机与状态轨迹

- 需求：补齐 `CREATED → PAID → SHIPPED → COMPLETED` 与取消链路，非法流转返回 409，每次状态变更记录操作人、traceId 与前后状态
- 实现：`OrderStatus.canTransition()`、`OrdOrderServiceImpl.transitionStatus()` 写 `ord_order_status_log`、`/order/order/ship`、`/order/order/complete`、`/order/order/traces/{orderNo}`
- 质量：单测覆盖全组合非法流转、并发重复支付、终态再取消
- **验收**：支付 → 发货 → 完成全链路成功；重复支付返回 409；`ord_order_status_log` 至少 4 条且 `traceId` 与接口响应头一致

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
- 验收：`powershell -File scripts/fault-inject.ps1 -Mode all` 造数后，在 xxl-job 控制台手动触发 4 个任务，核对关单回滚、`DIFF` 标记、PENDING 重发与低库存告警

## Day 8 · 迭代七：异常契约与接口自动化回归

- 需求：统一业务错误码与异常响应体（带 traceId）、`@Valid` 参数校验，把核心链路固化为可重复执行的回归脚本
- 实现：`OrderExceptionAdvice` + `CreateOrderRequest` 校验注解 + `scripts/api-regression.ps1`
- **验收**：一条命令跑完登录、下单、幂等、支付、发货、完成、轨迹、流水、消息、缓存统计、CSV 导出、抢购取消，全部 PASS 并输出 traceId 清单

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

## Day 12 · 交付验收与答辩

- 整理从零部署文档、接口契约、架构图、压测报告、回归脚本、故障演练记录、PR 记录
- 在干净数据库按 `scripts/init-db.bat` 重建环境，完整演示：下单 → 抢购 → 支付 → 发货 → 完成 → 取消 → 超时关单 → 对账 → 死信重投 → 低库存告警
- 答辩按「为什么用这个中间件 / 如何保证一致性 / 出过什么故障怎么修 / 量化结果」四问回答
- **验收**：演示一次通过；简历项目描述能讲清个人负责模块、技术决策与量化成果