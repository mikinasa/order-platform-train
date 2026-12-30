# 订单履约与抢购平台：端到端自测手册

> 本文面向「我想自己从头到尾把整个项目完整测一遍」的场景，按**时间顺序**写明每一步用哪个账号、点哪里、看什么结果、什么时候必须切换账号。
> 以 `extend` 分支（功能最全）为基准；`prd` 分支只有阶段 0、2、3、4、7、8、9（无购物车批量下单、优惠券、退款单与 Flowable 审批），`main` 是学员空基座，不能按本手册完整演示。

---

## 1. 测试前准备

### 1.1 启动顺序与访问入口

环境已装好时，按以下顺序确认服务在线（**网关必须在 System 之后启动**，否则动态路由缓存为空）：

| 顺序 | 组件 | 地址 | 账号 / 备注 |
| --- | --- | --- | --- |
| 1 | MySQL 8 | `127.0.0.1:3306` | `root / etoak`（本机），库 `orderplatform` |
| 2 | Redis | `127.0.0.1:6379` | 无密码 |
| 3 | RabbitMQ | `http://localhost:15672` | `admin / admin123` |
| 4 | Nacos 3.2.2 | `http://localhost:18080`（控制台）、`8848`（API） | 无鉴权，配置在 `DEFAULT_GROUP` |
| 5 | xxl-job-admin | `http://localhost:9080/` | `admin / admin123` |
| 6 | MinIO | `http://localhost:9001`（控制台）、`9000`（API） | `minioadmin / minioadmin123`，桶 `order-product` |
| 7 | System 服务 | `7001` | `jeecg-system-cloud-start`，启动时写网关路由到 Redis |
| 8 | Demo 业务服务 | `7002` | `jeecg-demo-cloud-start`，含业务/Flowable/MQ/xxl-job 执行器/MinIO |
| 9 | Gateway 网关 | `9999` | 统一入口，所有前端请求经此转发 |
| 10 | 前端 | `http://localhost:3100` | Vue3 管理后台 |

一键脚本：`scripts\start-middleware.bat` → `scripts\start-backend.bat` → `pnpm -C jeecgboot-vue3 dev`。
干净重建数据库：`scripts\init-db.bat`（导入 `sql/init.sql` + `sql/flowable-schema.sql`，65 张表、13 张 `ord_*`、39 张 `ACT_*`、39 条 `order:` 权限、4 个 xxl-job）。**不要用 PowerShell 管道 `Get-Content | mysql` 导 SQL**，中文会变 `???`，必须用 `.bat` 或原始字节重定向 + `--default-character-set=utf8mb4`。

### 1.2 三个测试账号（密码全部为 `admin123`）

| 账号 | 姓名 / 角色 | 左侧「实训业务」可见菜单 | 能做什么 / 不能做什么 |
| --- | --- | --- | --- |
| `zhangsan` | 张三 / **商品管理员** | 商品管理 | 仅可新增/编辑/删除商品、上传图片、刷新缓存统计、查看商品详情；**看不到优惠券、订单、购物车、地址、退款、库存流水、对账记录、消息运维、业务审计** |
| `ceshi` | 测试用户 / **订单客服**（语义为商城下单用户） | 商品管理（只读）、订单管理、收货地址、购物车、优惠券、售后退款 | 可维护地址与购物车、领券、下单/抢购/批量下单、模拟支付/取消/导出/状态轨迹、申请退款；**商品行操作只有查看；不能发货/完成/死信重投，不能审批或查看库存流水、对账记录、消息运维、业务审计** |
| `admin` | 管理员 / **全部权限** | 全部 10 个业务菜单 | 拥有全部按钮权限，含发货/完成、死信重投、库存流水、对账记录、缓存统计、消息运维、退款直审与 Flowable 代审、业务审计；xxl-job 控制台也是 `admin / admin123` |

### 1.3 什么时候切换账号（一图流）

```text
阶段 0  admin    登录与界面基线、确认菜单/页签/图标正常
阶段 1  zhangsan 商品管理员：维护商品 + MinIO 上传图片 + 刷新缓存统计
        ceshi    切账号验证 RBAC：商品按钮消失、订单/地址/购物车/优惠券/退款菜单出现
阶段 2  ceshi    订单客服：新增收货地址 / 领取优惠券 / 加入购物车
阶段 3  ceshi    普通下单 → 模拟支付 → 取消 / 轨迹 / CSV / 站内信
        admin    切账号：发货 → 完成 → 库存流水核对
阶段 4  ceshi    抢购下单（Redis+Lua）→ 取消回滚；admin 可在库存流水核对回滚
阶段 5  ceshi    购物车批量结算 → 地址快照 + 优惠券核销 → 取消回退
阶段 6  ceshi    申请三档金额退款
        admin    切账号代审 Flowable 三级节点（通过 / 驳回）
阶段 7  admin    消息运维：查 CONSUMED、死信/待发重投
阶段 8  admin    xxl-job 控制台手动「立即执行」4 个任务
阶段 9  admin    查看限流 429 拦截与业务审计脱敏记录（由 ceshi 触发领券）
阶段 10 admin    一键回归脚本（可选）
```

> 角色分工原则：**交易主链路（地址、购物车、领券、下单、支付、取消、退款申请）由订单客服 `ceshi` 完成**；`zhangsan` 只负责商品主数据，不参与交易与优惠券；**履约（发货/完成）、库存流水、对账记录、消息运维、死信重投、退款审核与审批、业务审计归 `admin`**。
> 关于 Flowable 审批为何切 `admin`：流程变量中 `service_review=admin`、`manager_review=zhangsan`、`finance_review=admin`，而 `zhangsan` 未被授予 `order:refund:task:*` 权限，前端看不到审批按钮；后端 `RefundWorkflowService.complete()` 只允许 `admin` 或任务 `assignee` 审批，所以 Web 端由 `admin` **代审全部节点**，`ceshi` 只负责申请退款。这也正好演示了「申请人与审批人分离」。

---

## 2. 从头到尾的完整测试步骤

### 阶段 0：登录与界面基线（账号：`admin`）

1. 打开 `http://localhost:3100`，输入 `admin / admin123` + 图形验证码，点击登录。
2. 观察登录页：项目主题「订单履约与抢购平台」、项目 Logo，无手机登录/二维码登录/注册入口。
3. 进入后应停留在 `/order/OrdOrderList`（订单管理），顶部页签栏只有「订单管理」；左侧菜单仅「系统管理（用户管理、角色管理）」和「实训业务」两项，主页/系统监控/消息中心/工作台/部门管理等无效平台入口均已隐藏，右上角用户下拉仅保留「密码修改」「退出系统」。
4. 展开「实训业务」：10 个菜单均带图标（含「优惠券」的礼券图标），中文正常无 `???`。
5. 点击「商品管理」：应在当前布局内**新增一个「商品管理」页签**，侧边栏与顶栏保留，不跳整页；商品名称为「无线蓝牙耳机 / 机械键盘 87键 / 保温杯 500ml / 限量联名礼盒 / 入门级有线鼠标」。
6. 右上角依次验证：中英文切换、搜索框输入「订单」能搜到「实训业务 > 订单管理」（只搜菜单，不搜业务数据）、用户头像与「管理员」显示正常。

**预期**：登录、页签、菜单、图标、中文、搜索全部正常，为后续测试建立基线。

---

### 阶段 1：商品主数据 + MinIO 图片 + Redis 缓存（切换账号：`zhangsan` → `ceshi`）

**1.1 用 `zhangsan / admin123` 登录**（退出 admin 或新开无痕窗口）：

1. 左侧仅有「商品管理」（无「优惠券」），验证角色菜单隔离与「商品管理员不参与交易与优惠券」的权限边界。
2. 进入「商品管理」，点「新增商品」：填 SKU `SKU-TEST-01`、名称 `测试商品-实训`、类目 `数码`、单价 `128`、库存 `20`、预警阈值 `5`、状态上架，保存。
3. 在该行点「上传图片」：选一张本地 `image/*` 且小于 5MB 的图片；成功后列表「图片」列出现缩略图。
   - 打开 MinIO 控制台 `http://localhost:9001` →桶 `order-product` → `product/` 下能看到 `{productId}/{uuid}.{ext}` 对象，说明图片真的进了对象存储。
4. 点「刷新缓存统计」：命中/未命中次数随查询变化，命中率上升（Redis 详情缓存生效）。
5. 点「编辑」改单价为 `138`、库存 `25`，再点「删除」删除测试商品；观察 MinIO 中对应图片对象被同步清理。

**1.2 切换账号：`ceshi / admin123`**：

1. 进入「商品管理」：顶部**没有「新增商品」「刷新缓存统计」**，行操作没有「上传图片/编辑/删除」，证明按钮级权限（`v-auth` + `@RequiresPermissions`）生效。
2. 左侧**出现**订单管理、收货地址、购物车、优惠券、售后退款等交易菜单；库存流水、对账记录、消息运维、业务审计仍不可见，说明角色切换即时生效。

---

### 阶段 2：收货地址、优惠券、购物车（账号：`ceshi`）

沿用阶段 1.2 的 `ceshi / admin123` 登录，**不需要切回 admin**。地址、优惠券、购物车都按 `user_id` 隔离，所以 `ceshi` 看不到 `admin` 的 `addr-default-admin` 与预领券，需要自己建、自己领。

1. **收货地址**：进入「收货地址」，初始为空；点「新增地址」填 `赵六 / 13900139000 / 浙江省杭州市西湖区文三路 88 号`，勾选默认地址并保存。（系统种子地址 `张三 / 13800138000` 属于 `admin`，仅 admin 可见。）
2. **优惠券**：进入「优惠券」，看到两张模板 `C100-20`（满100减20，固定额）、`C90-09`（满90享9折封顶50）；顶部提示「我的优惠券：0 张（可用 0 张）」。分别点两张券的「领取」，变为「我的优惠券：2 张（可用 2 张）」。
3. **购物车**：进入「购物车」→「加入购物车」，选商品 `100001` 数量 2，再选 `100002` 数量 1；同商品重复加购数量会自动累加。列表确认 2 条记录且均为「已勾选」。

---

### 阶段 3：普通下单 → 履约 → 消息 → 流水（账号：`ceshi` 下单 → 切换 `admin` 履约与核对）

1. **创建订单**：进入「订单管理」→「创建订单」，选 `SKU-10001 无线蓝牙耳机`，数量 `1`，提交。记下订单号 `ORD...`。
   - 预期：`ord_order` 状态 `CREATED`、`user_id=ceshi`，`ord_order_item` 1 条，`ord_product.stock` 减 1，`ord_stock_log` 新增 `ORDER_DEDUCT` 负数流水。
2. **消息链路**：MQ 消费后会向 `ceshi` 写入一条真实站内信（`notice_type='system'`、`sys_announcement_send.user_id` 为 `sys_user.id`），刷新页面后右上角小铃铛出现红色未读角标，点击弹出「订单创建通知：ORD...」。RabbitMQ 控制台 `http://localhost:15672` 的 `order.created.queue` 有入队/出队记录。若要查看 `ord_message_log` 的 `PENDING → SENT → CONSUMED` 状态机，留到阶段 7 切换 `admin` 后在「消息运维」统一查看。
3. **状态机流转（切换 `admin / admin123`）**：退出 `ceshi` 后以 `admin` 登录，在「订单管理」对该订单依次执行：
   - `PAID` →「发货」→ `SHIPPED`
   - `SHIPPED` →「完成」→ `COMPLETED`
   - `ceshi` 无发货/完成按钮（按钮级权限 `v-auth` + `@RequiresPermissions` 生效）；每一步点「详情」或「状态轨迹」查看 `ord_order_status_log`（含 `from_status / to_status / operator / trace_id`）。
4. **非法流转校验**：对 `COMPLETED` 订单不能再模拟支付/发货；接口回归脚本会验证非法流转返回 `409`。
5. **库存流水（`admin`）**：进入「库存流水」，按订单号或商品 ID 筛选，核对 `before_stock / after_stock / change_qty / biz_type`，与商品当前库存一致。
6. **CSV 导出（`ceshi` 或 `admin`）**：订单页点「导出CSV」，下载文件含刚创建的订单号（UTF-8 BOM，Excel 打开中文不乱码）。

---

### 阶段 4：抢购下单与取消回滚（账号：`ceshi`）

1. 订单页点「抢购下单」，选 `SKU-10003 保温杯 500ml` 数量 `2`，提交。
   - 此时先经 Redis + Lua 原子预扣 `ord:product:stock:100003`，再在 MySQL 事务中条件扣减落库；可用 `redis-cli GET ord:product:stock:100003` 与数据库 `ord_product.stock` 对照，两者一致。
2. 对这笔 `CREATED` 订单点「取消订单」：
   - 订单状态变 `CANCELLED`；
   - `ord_stock_log` 新增 `ORDER_ROLLBACK` 正数流水；
   - 商品库存与 Redis 库存均回滚到下单前数值。

---

### 阶段 5：购物车批量结算 + 地址快照 + 优惠券核销/回退（账号：`ceshi`）

1. 确认阶段 2 的购物车里已有 `100001 × 2` 和 `100002 × 1`（若无则重新加入）。
2. 订单页点「购物车批量结算」，弹窗中：
   - 收货地址选阶段 2 新增的 `赵六 13900139000 浙江省杭州市西湖区文三路 88 号（默认）`；
   - 优惠券选本人领取的 `满100减20（C100-20，满100）`（下拉项仅显示 `ceshi` 自己持有的用户券）；
   - 金额预览应为：商品金额 `¥697.00`（199×2 + 299×1）、预计优惠 `-¥20.00`、应付 `¥677.00`。
3. 提交生成多明细订单，核对：
   - 「订单管理」该订单 `goods_amount=697 / discount_amount=20 / total_amount=677`，收货人/手机号/地址为下单瞬间的快照值（之后修改或删除地址，历史订单不变）；
   - 「订单详情」有 2 条明细；
   - 「库存流水」按该订单号筛出 2 条 `ORDER_DEDUCT`（`admin` 可见）；
   - 「优惠券」顶部可用券少 1 张，`C100-20` 对 `ceshi` 变为 `USED`；
   - 购物车中已结算商品被清空。
4. 对该订单点「取消订单」：库存逐 SKU 回滚、优惠券恢复为 `UNUSED`（顶部可用券回到 2 张）。
5. 幂等验证（可选）：相同 `requestId` 重复提交批量下单，第二次返回 `409 重复请求`，不会产生第二笔订单。

---

### 阶段 6：售后退款 + Flowable 分级审批（账号：`ceshi` 申请 → 切换 `admin` 审批）

**6.1 用 `ceshi / admin123` 申请退款**：先创建 3 笔已支付订单（「创建订单」+「模拟支付」）覆盖三档金额，再逐笔到「售后退款」点「申请退款」：

| 用例 | 下单内容 | 金额 | 审批路径 | 最终预期 |
| --- | --- | --- | --- | --- |
| 一级 | `100001 × 1` | ¥199 | 客服初审 `service_review` → 通过 | 1 步 `APPROVED`，订单 `REFUNDED`，库存 +1 |
| 二级 | `100002 × 2` | ¥598 | 客服初审 → 主管审批 `manager_review` → 通过 | 2 步 `APPROVED`，订单 `REFUNDED`，库存 +2 |
| 三级 | `100002 × 5` | ¥1495 | 客服初审 → 主管审批 → 财务审批 `finance_review` → **驳回** | 3 步 `REJECTED`，订单从 `REFUNDING` 恢复为 `PAID`，库存不回滚 |

预期：生成 `ord_refund(APPLYING)`，订单状态进入 `REFUNDING`，自动启动 Flowable `refundApproval` 流程并把 `process_instance_id` 写回退款单。

**6.2 切换账号：`admin / admin123` 执行审批**（原因见 1.3 说明）：

1. 进入「售后退款」点「待办审批」，看到 `service_review` 任务（显示 `refundNo / orderNo / amount / assignee`），点「通过」。
   - 一级用例直接返回 `APPROVED`；二级/三级用例返回 `NEXT:manager_review`，关闭弹窗后**再次点「待办审批」**处理下一节点，依此类推；三级最后一节点点「驳回」。
2. 点「流程轨迹」：一级 1 个节点、二级 2 个节点、三级 3 个节点；可在 Flowable `ACT_RU_TASK`（运行中）/ `ACT_HI_TASKINST`（历史）核对。
3. 回到「订单管理」确认订单状态与库存回滚结果符合上表；切换 `admin` 在「库存流水」可见 `ORDER_REFUND` 流水。
4. **管理员直审（另一种路径）**：退款单行操作「审核通过 / 驳回」会终止未结束的 Flowable 实例再直接改订单状态，适合快速演示，不会留下悬挂待办。

---

### 阶段 7：消息运维与死信重投（账号：`admin`）

1. 进入「消息运维」，查看 `ord_message_log`：`PENDING`（待发/待确认）、`SENT`（已 Confirm）、`CONSUMED`（已消费且有站内信）。
2. 对某条 `PENDING` 记录点「单条重投」，观察状态推进到 `CONSUMED`。（演示数据里特意保留一条 `PENDING`，并暂停了 `retryPendingMessageJob` 的定时调度，避免它被自动消费；阶段 8 可手动触发恢复。）
3. 订单页点「死信/待发重投」：调用 `/order/order/dlq/retry`，把 `order.dlx.queue` 中的死信消息重新投回主队列并补发 `PENDING` 记录。
4. 可配合故障注入脚本造数（见阶段 10），让重投效果更直观。

---

### 阶段 8：xxl-job 手动「立即执行」4 个任务（账号：`admin`）

打开 `http://localhost:9080/` → `admin / admin123` →「任务管理」，执行器为 `jeecg-demo`（group=3，BEAN 模式），逐个点「执行」即手动触发（`TriggerTypeEnum.MANUAL`，暂停状态也能手动执行）：

| 任务描述 | JobHandler | 手动执行后去哪看结果 |
| --- | --- | --- |
| **超时未支付订单自动关单** | `closeTimeoutOrderJob` | 制造一笔 30 分钟前的 `CREATED` 订单（或用故障脚本 `-Mode timeout`），执行后订单变 `TIMEOUT`，库存回滚并写 `ORDER_TIMEOUT` 流水 |
| **订单日终对账** | `dailyReconcileJob` | 「对账记录」新增当天 `biz_date` 记录，比对 `ord_order_item` 金额与 `ord_stock_log` 扣减金额，正常显示「一致」`diff_amount=0` |
| **本地消息表待发重投** | `retryPendingMessageJob` | 「消息运维」中 `PENDING` 记录被补偿重发 |
| **低库存巡检告警** | `stockAlertJob` | `SKU-10005 入门级有线鼠标` 库存 5、预警阈值 10（已低于阈值），巡检后 `admin` 右上角铃铛出现未读角标，点开可查看「低库存预警」站内信（Redis `SETNX ord:stock:alert:*` 1 小时去重） |

「调度日志」可查看每次手动触发的执行结果与日志。

---

### 阶段 9：限流与业务审计（触发：`ceshi` → 查看审计：`admin`）

1. 在「优惠券」页连续点「领取」超过 20 次/分钟，第 21 次返回 `429` 限流；也可用脚本 `scripts\extend-regression.ps1` 自动验证（脚本使用 admin token）。
2. 切换 `admin / admin123`，进入「业务审计」（仅管理员有 `order:audit:list` 权限），筛选 `RATE_LIMIT_REJECT` 可见限流拦截记录；查看订单/退款等审计记录，`detail` 中手机号已脱敏为 `139****9000`、地址截断加 `****`，不含明文手机号。
3. 每条审计/状态轨迹都带 `trace_id`，与响应头 `X-Trace-Id` 对应，可用于排障串联。

---

### 阶段 10：一键自动化回归（可选，验证全链路无回归）

在项目根目录用 PowerShell 依次执行：

```powershell
. ./scripts/api-regression.ps1        # 基线 19/19 PASS：商品/下单/幂等/状态机/库存流水/MQ/缓存/抢购
. ./scripts/extend-regression.ps1     # 方案A 20/20 PASS：地址/购物车批量/券核销回退/Flowable/限流/审计
. ./scripts/flowable-regression.ps1   # 审批流 16/16 PASS：一/二/三级路径与驳回恢复
```

压测与故障注入（进阶）：

```powershell
. ./scripts/stress-test.ps1                    # 10 并发抢购，验证不超卖
. ./scripts/fault-inject.ps1 -Mode all         # 注入 PENDING/超时/低库存/死信
# 再到 xxl-job 执行对应任务，或点「死信/待发重投」验证补偿恢复
```

自动化脚本等价于把阶段 2～9 的关键断言跑一遍，适合改动代码后快速复测。

---

## 3. 关键数据核对速查

| 核验点 | 位置 / 表 | 正确表现 |
| --- | --- | --- |
| 角色分工 | `sys_user_role` / `sys_role_permission` | `zhangsan` 商品管理员（仅商品主数据）、`ceshi` 订单客服（交易主链路与退款申请）、`admin` 全权（履约、运维、审批与审计） |
| 菜单与页签 | `sys_permission` | 一级「实训业务」`component='layouts/RouteView'`；无「工作台」；优惠券图标 `ant-design:gift-outlined` |
| 商品图片 | `ord_product.image_url` + MinIO `order-product` 桶 | 上传后 URL 可匿名 GET，替换/删除商品时旧对象被清理 |
| 缓存统计 | Redis `ord:cache:hit` / `ord:cache:miss` | 多次查询详情后命中率上升；写操作后 `ord:product:detail:{id}` 被删除 |
| 下单与库存 | `ord_order` / `ord_order_item` / `ord_stock_log` | 客服下单 `user_id=ceshi`；每次扣减/回滚各一条流水，`before_stock`/`after_stock` 连续 |
| 消息状态 | `ord_message_log` | `PENDING → SENT → CONSUMED`，`payload` 保留事件 JSON，`retry_count` 记录重试 |
| 批量下单金额 | `ord_order` | `100001×2 + 100002×1 + C100-20`：`697 - 20 = 677` |
| 审批三档 | `ord_refund` / `ACT_*` | `≤200` 1 节点；`200~1000` 2 节点；`>1000` 3 节点；驳回恢复原订单状态 |
| 定时任务 | `xxl_job_info` / `xxl_job_log` | 4 个 handler，手动执行在调度日志中 `trigger_type=MANUAL` |

常用核对 SQL：

```sql
SELECT order_no, status, goods_amount, discount_amount, total_amount, receiver, phone, coupon_code
FROM ord_order ORDER BY create_time DESC LIMIT 10;

SELECT * FROM ord_stock_log ORDER BY create_time DESC LIMIT 10;

SELECT message_id, status, retry_count, create_time FROM ord_message_log ORDER BY create_time DESC LIMIT 10;

SELECT refund_no, order_no, amount, status, process_instance_id FROM ord_refund ORDER BY create_time DESC LIMIT 10;

SELECT biz_type, biz_no, operator, detail, trace_id FROM ord_audit_log ORDER BY create_time DESC LIMIT 10;
```

---

## 4. 常见异常与处理

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 菜单/商品名全是 `???` | 用 PowerShell 管道导 SQL 导致中文重编码 | 用 `scripts\init-db.bat` 或原始字节 + `--default-character-set=utf8mb4` 重新导入 |
| 新接口全部返回 `510 无权限` | 新增权限入库后 Redis Shiro 授权缓存未失效 | `redis-cli DEL "shiro:cache:org.jeecg.config.shiro.ShiroRealm.authorizationCache:<userId>"` 后重新登录 |
| 网关 `/sys/**` 或 `/order/**` 返回 404 | Gateway 先于 System 启动，Redis 路由缓存为空 | 先启动 System(7001)，再重启 Gateway(9999) |
| 验证码收不到 / 登录失败 | 验证码 60 秒过期，或中文 Windows 未设 UTF-8 | 刷新验证码重新登录；JVM 启动统一加 `-Dfile.encoding=UTF-8` |
| 点击业务菜单跳成独立白页、无页签 | 一级菜单 `order_root.component` 为空 | 确认 `sys_permission` 中 `order_root.component='layouts/RouteView'`（已在 `sql/init.sql`、`sql/order-permissions.sql` 修复） |
| 菜单图标变灰点 | 图标名不在 Ant Design 图标集 | 换用 `src/components/Icon/data/icons.data.ts` 中存在的图标，如 `ant-design:gift-outlined` |
| 领券/下单返回 `429` | Redis Lua 限流生效（领券 20/60s、下单 60/60s） | 等待 1 分钟，或切换 `admin` 进入「业务审计」查看 `RATE_LIMIT_REJECT` |
| 退款审批提示「无权审批该任务」 | 非任务处理人且非 `admin` | 用 `admin` 代审，或切换至任务 `assignee` 对应账号并确保其有 `order:refund:task:complete` 权限 |
| xxl-job 手动执行无日志 | 执行器 `jeecg-demo` 未在线 | 确认 7002 服务运行且「执行器管理」能看到 `jeecg-demo` 机器地址 |
