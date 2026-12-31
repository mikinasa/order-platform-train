# 订单履约与抢购平台（JeecgBoot 微服务实训）

面向 12 天 Java 全栈实战实训：基于 JeecgBoot 3.9.6 微服务版裁剪改造，老师把架构、环境、权限底座和业务骨架固化在本仓库，学生从 `main` 拉出个人分支，**不搭架子、直接写业务**，最终交付一个可演示、可压测、可写进简历的完整项目。

技术栈：JDK 17 · Spring Boot 4.1.0 · Spring Cloud 2025.1.2 · Spring Cloud Alibaba 2025.1.0.0（Nacos 3.2.2）· MyBatis-Plus + Druid · Apache Shiro + JWT · Redis · RabbitMQ · xxl-job · MinIO（拓展）· Vue3 + TypeScript + Vite + Ant Design Vue + Pinia · MySQL 8

教学精简版：仅保留登录/RBAC、数据字典、操作日志、代码生成器、Feign、Swagger、动态路由、Redis、RabbitMQ、xxl-job 与 `ord_*` 业务主线；已移除积木报表、ChatBI、AI RAG/AI 应用平台、低代码在线表单/报表、Quartz、第三方登录/OAuth2、对象存储/云厂商 SDK、官方示例与演示菜单，前端同步移除 AI 助手与示例页面。平台底座表作为黑盒，不要求学生记忆。

## 分支说明（实训）

- `main`：学员起点基座，保留可启动的瘦身后平台底座、SQL 建表、登录/RBAC、商品与订单空接口和 `TODO DayN` 入口；每日任务见 `docs/TASK-CARDS.md`
- `prd`：完整参考项目，含订单状态机、库存流水、Redis 缓存与 Lua 原子预扣、RabbitMQ 可靠消息与本地消息表、xxl-job 四个真实任务、9 个单元测试、工程脚本与完整前端页面，用于课堂演示与对照开发
- `extend`：基于 `prd` 的进阶扩展分支（方案 A），新增购物车与多明细批量下单、收货地址与订单快照、金额拆分与优惠券、退款售后、Redis Lua 接口限流与业务审计脱敏，共 13 张 `ord_*` 业务表、37 条 `order:` 权限、5 个新增前端页面
- 学员分支：`dev/<姓名>`，从 `main` 切出，操作见 `docs/BRANCH-GUIDE.md`

## 一、老师准备（开班前一次）

1. 在 Git 平台创建私有仓库，本目录推送到 `main`，打 `scaffold-v1` tag；开启 `main` 分支保护（禁止直接 push、PR 需老师批准）
2. 把 `docs/TASK-CARDS.md` 发给学生，说明分支规范与每日验收标准
3. 每日参考实现放 `solution/day-N` 分支，讲评时公开，**不合并进 `main`**，详见 `docs/BRANCH-GUIDE.md`

## 二、本地部署与启动

**不使用 Docker**，所有中间件在学生本机安装运行。完整步骤见 `docs/LOCAL-SETUP.md`。

快速流程：

```bat
scripts\init-db.bat           :: 导入 sql/init.sql，单库 orderplatform 含系统表+调度表+业务表
scripts\start-middleware.bat  :: 按本机路径拉起 Redis / RabbitMQ / Nacos / xxl-job-admin
```

在 IDEA 中按顺序启动（VM 参数统一加 `-Dfile.encoding=UTF-8 -Dspring.profiles.active=dev -DMYSQL_PASSWORD=<本机MySQL密码>`，或打包后运行 `scripts\start-backend.bat`）：

| 顺序 | 启动类 | 端口 | 说明 |
| --- | --- | --- | --- |
| 1 | `com.alibaba.nacos.JeecgNacosApplication`（`jeecg-cloud-nacos`） | API 8848 / 控制台 18080 | Nacos 3.2.2，先导入 `sql/nacos-schema.sql`，再运行 `scripts\import-nacos-config.bat` |
| 2 | `JeecgSystemCloudApplication`（`jeecg-system-cloud-start`） | 7001 | 系统管理、登录与 RBAC 权限；启动时写入网关路由到 Redis |
| 3 | `JeecgDemoCloudApplication`（`jeecg-demo-cloud-start`） | 7002 | 实训业务服务（依赖 `jeecg-module-order`） |
| 4 | `JeecgGatewayApplication`（`jeecg-cloud-gateway`） | 9999 | 统一网关、JWT 鉴权、动态路由（须在 System 之后启动） |
| 5 | `XxlJobAdminApplication`（`jeecg-cloud-xxljob`） | 9080 | 调度中心，内置且已指向 `orderplatform` |
| 6 | `jeecgboot-vue3`：`pnpm install && pnpm dev` | 3100 | 前端管理后台 |
| 7 | `scripts\start-minio.bat`（拓展） | 9000 / 9001 | MinIO 对象存储，商品图片上传与展示 |

访问入口：

| 地址 | 账号 |
| --- | --- |
| 前端 `http://localhost:3100` | admin / admin123 |
| Nacos 控制台 `http://localhost:18080` | 默认未开启鉴权 |
| RabbitMQ `http://localhost:15672` | admin / admin123 |
| MinIO 控制台 `http://localhost:9001` | minioadmin / minioadmin123 |
| xxl-job `http://localhost:9080/` | admin / admin123 |

## 三、仓库结构与已打通能力

| 路径 | 说明 |
| --- | --- |
| `jeecg-boot/jeecg-boot-base-core` | JeecgBoot 核心公共：统一返回体、异常、Shiro 权限、数据权限、日志注解、字典、Redis 工具 |
| `jeecg-boot/jeecg-module-system` | 系统管理：登录、用户/角色/菜单/部门、按钮权限、数据字典、操作日志、代码生成器 |
| `jeecg-boot/jeecg-server-cloud/jeecg-cloud-gateway` | 微服务网关，动态路由来自数据库 `sys_gateway_route` 与 Redis 缓存 |
| `jeecg-boot/jeecg-server-cloud/jeecg-system-cloud-start` | 系统服务（7001） |
| `jeecg-boot/jeecg-server-cloud/jeecg-demo-cloud-start` | 实训业务启动服务（7002），已接入 `jeecg-boot-starter-cloud`、`jeecg-boot-starter-job` |
| `jeecg-boot/jeecg-boot-module/jeecg-module-order` | **迁移的实训业务模块**：商品/订单/明细/库存流水/对账/消息幂等、RabbitMQ 发布消费与死信、xxl-job 任务骨架 |
| `jeecg-boot/jeecg-server-cloud/jeecg-cloud-nacos/docs/DEFAULT_GROUP` | 本地 Nacos 配置导入文件（已改为本机地址与 `orderplatform` 单库） |
| `jeecgboot-vue3` | Vue3 + TS + Ant Design Vue 前端，自带动态菜单与按钮级权限 |
| `sql/init.sql` + `sql/order-tables.sql` | 单库 `orderplatform` 统一初始化：59 张表（`main`/`prd`：43 张 `sys_*` + 8 张 `xxl_job_*` + 1 张 `flyway_schema_history` + 7 张 `ord_*`；`extend` 为 65 张表、13 张 `ord_*`）+ 精简菜单权限、3 条网关路由；已移除积木报表、ChatBI、AI RAG、低代码在线表单/报表、Quartz、第三方登录/OpenAPI/示例数据表与菜单 |

学生可直接复用的底座：真实登录与 RBAC、菜单与按钮权限、代码生成器、数据字典、操作日志、`@RequiresPermissions`、幂等防重、订单主链路、RabbitMQ 消费者（手动 ACK + 幂等 + 死信）、xxl-job 执行器与两个任务骨架。

代码中所有 `TODO DayN` 就是学生的任务入口，配合 `docs/TASK-CARDS.md` 使用。

需求与设计文档：`docs/模拟需求文档.md`（业务方提出的模拟需求，基线 FR-01～FR-29 + `extend` 扩展 FR-30～FR-37）与 `docs/技术设计文档.md`（技术选型、表结构、接口与逐条实现方案）。

## 四、学生开发流程

详见 `docs/BRANCH-GUIDE.md`。简述：Fork 老师仓库 → 建 `dev/<姓名>` 分支 → 按任务卡逐日开发并每天提交 → 提 PR 由老师验收。

## 五、结业验收

- 功能：登录与权限 → 商品 → 下单 → 异步事件 → 超时关单 → 日终对账全链路可演示
- 工程：`mvn -DskipTests compile` 与 `pnpm build` 通过，本地一键启动全部中间件
- 产出：接口文档、架构图、JMeter 压测对比报告、3 分钟演示视频、简历项目描述

## 六、端到端自测

`extend` 完整功能从头到尾怎么测、用哪个账号、何时切换账号，见 `docs/SELF-TEST-GUIDE.md`；功能与业务逻辑详解见 `docs/FEATURES.md`。
