# 本地部署指南（Windows，不使用 Docker）

所有中间件在学生本机安装并前台启动，端口固定如下，与 Nacos 配置一一对应：

| 组件 | 端口 | 控制台 / 说明 |
| --- | --- | --- |
| MySQL 8 | 3306 | 单库 `orderplatform`，含 JeecgBoot 系统表 + xxl-job 调度表 + `ord_*` 业务表 |
| Redis | 6379 | 无密码 |
| RabbitMQ | 5672 / 15672 | 控制台 `http://localhost:15672`，账号 admin / admin123 |
| Nacos 3.2.2（内置模块） | 8848 (API) / 18080 (控制台) | 控制台 `http://localhost:18080`，默认关闭鉴权；配置存储用本机 MySQL `nacos` 库 |
| xxl-job-admin | 9080 | `http://localhost:9080/`（自动跳转 `/auth/login`），账号 admin / admin123 |

后端端口：gateway 9999、jeecg-system 7001、jeecg-demo（业务服务）7002、xxl-job 执行器默认 9999；前端 3100。

## 第 1 步：初始化 MySQL 单库

执行统一脚本 `sql/init.sql`（内含建库语句，52 张平台/调度表与初始数据），再执行 `sql/order-tables.sql` 导入 6 张 `ord_*` 业务表，合计 58 张表：

```bash
mysql -h 127.0.0.1 -P 3306 -u root -p --default-character-set=utf8mb4 < sql/init.sql
mysql -h 127.0.0.1 -P 3306 -u root -p --default-character-set=utf8mb4 < sql/order-tables.sql
```

或直接双击 `scripts/init-db.bat`（按提示输入本机 MySQL root 密码，已自动依次导入两个脚本）。初始化完成后确认：

```sql
SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='orderplatform'; -- 58
SELECT COUNT(*) FROM orderplatform.ord_product;                                     -- 4
SELECT COUNT(*) FROM orderplatform.sys_permission WHERE id LIKE 'order_%';          -- 9
```

## 第 2 步：安装并启动 Redis

Windows 官方版已停止维护，推荐下载 `Redis-x64-5.0.14.1.zip` 解压到 `D:\tools\redis`，双击 `redis-server.exe` 启动，`redis-cli.exe ping` 返回 `PONG` 即成功。

## 第 3 步：安装并启动 RabbitMQ

RabbitMQ 3.13 对应 Erlang 26.x：

1. 安装 Erlang 26.2.1（64 位）与 RabbitMQ 3.13.0（Windows 安装包，自动注册服务）
2. 管理员身份执行（路径按实际安装位置调整）：
   ```bat
   cd /d "C:\Program Files\RabbitMQ Server\rabbitmq_server-3.13.0\sbin"
   rabbitmq-plugins enable rabbitmq_management
   rabbitmqctl add_user admin admin123
   rabbitmqctl set_user_tags admin administrator
   rabbitmqctl set_permissions -p / admin ".*" ".*" ".*"
   ```
3. 打开 `http://localhost:15672`，用 admin / admin123 登录

## 第 4 步：启动 Nacos 3.2.2 并导入项目配置（已实测验证）

> **为什么不能用 Nacos 2.3.0**：本项目 `nacos-client` 为 **3.1.1**，连 Nacos 2.3.0 服务端会出现拉到空配置（`config is empty`）的问题。仓库自带 `jeecg-cloud-nacos` 模块内嵌 **Nacos 3.2.2**，与客户端完全配套。

1. 建 Nacos 自己的存储库 `nacos`（13 张表，与业务库 `orderplatform` 互不干扰）：
   ```bash
   mysql -h 127.0.0.1 -P 3306 -u root -p --default-character-set=utf8mb4 < sql/nacos-schema.sql
   ```
2. 打包 Nacos 模块（只需一次）：
   ```bash
   cd jeecg-boot/jeecg-server-cloud/jeecg-cloud-nacos && mvn package -DskipTests
   ```
3. 启动 Nacos（本机路径已预置在 `scripts/start-middleware.bat`，也可在 IDEA 运行 `com.alibaba.nacos.JeecgNacosApplication`，VM 参数加 `-Dfile.encoding=UTF-8`）。命令行参考：
   ```bat
   java -Dfile.encoding=UTF-8 -jar jeecg-cloud-nacos\target\jeecg-cloud-nacos-3.9.6.jar ^
     --db.url.0="jdbc:mysql://127.0.0.1:3306/nacos?characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true" ^
     --db.user=root --db.password=<本机MySQL密码>
   ```
   - API 地址：`http://127.0.0.1:8848/nacos`（微服务连接此地址，见根 `pom.xml` `config.server-addr=127.0.0.1:8848`）
   - 控制台地址：`http://localhost:18080`（Nacos 3.x 控制台独立在 18080 端口，默认未开启鉴权）
4. **导入配置（关键）**：直接双击 `scripts/import-nacos-config.bat` 自动导入 4 个配置文件（内部调用 Nacos 3.x 接口 `/nacos/v3/admin/cs/config` 并带 UTF-8 charset 头）；也可在 `http://localhost:18080` 配置列表中手动新建/导入 `jeecg-boot/jeecg-server-cloud/jeecg-cloud-nacos/docs/DEFAULT_GROUP/` 下文件（分组均为 `DEFAULT_GROUP`）：
   - `jeecg.yaml`（公共配置）
   - `jeecg-dev.yaml`（数据源、Redis、RabbitMQ、xxl-job，已改为本机地址与 `orderplatform` 单库）
   - `jeecg-gateway.yaml`（网关配置）
   - `jeecg-gateway-router.json`（备用 JSON 路由；网关默认 `data-type: database`，实际路由读 `sys_gateway_route` 表，`init.sql` 已写入 `/order/**`）

> - **中文 Windows 必加 `-Dfile.encoding=UTF-8`**：JDK 17 在中文 Windows 默认编码为 GBK，不加该参数会导致 Nacos 中文配置解析报 `MalformedInputException`。
> - `jeecg-dev.yaml` 中数据源密码为 `${MYSQL_PASSWORD:root}`，启动 Java 服务时传入 `-DMYSQL_PASSWORD=<本机MySQL密码>` 即可。

## 第 5 步：本地运行 xxl-job-admin（调度中心）

JeecgBoot 中执行器由 `jeecg-boot-starter-job` 嵌入业务服务；调度中心是独立 Web 应用：

1. 仓库已内置调度中心模块 `jeecg-boot/jeecg-server-cloud/jeecg-visual/jeecg-cloud-xxljob`，其 `application.properties` 已改为 `orderplatform` 单库与 `${MYSQL_PASSWORD:root}`，端口 9080，无需另下载：
   ```properties
   spring.datasource.url=jdbc:mysql://127.0.0.1:3306/orderplatform?useUnicode=true&characterEncoding=UTF-8&autoReconnect=true&serverTimezone=Asia/Shanghai
   spring.datasource.username=${MYSQL_USER:root}
   spring.datasource.password=${MYSQL_PASSWORD:root}
   ```
   > 调度表 `xxl_job_*` 已随 `sql/init.sql` 建在 `orderplatform` 中，无需另建库。
2. 在 IDEA 运行 `com.xxl.job.admin.XxlJobAdminApplication`（加 `-DMYSQL_PASSWORD=<本机MySQL密码>`）
3. 打开 `http://localhost:9080/`（admin / admin123，自动跳转 `/auth/login`）
4. 执行器管理中添加 AppName = `jeecg-demo`（自动注册），业务服务启动后可见机器地址

## 第 5.5 步：启动 MinIO（对象存储拓展，商品图片上传）

教学使用 MinIO GNU AGPLv3 社区版 `RELEASE.2025-04-22T22-12-26Z`（无需商业许可证；新版 AIStor 需要免费/商业许可）。不需要 Docker：

```bat
scripts\start-minio.bat
```

脚本会自动下载 `minio.exe` 到 `_runtime\bin\`，以 `MINIO_ROOT_USER=minioadmin`、`MINIO_ROOT_PASSWORD=minioadmin123` 启动，数据目录 `_runtime\minio-data`。

| 地址 | 说明 |
| --- | --- |
| `http://localhost:9000` | S3 API，Java SDK 与图片 URL 访问入口，桶 `order-product` |
| `http://localhost:9001` | MinIO 控制台，账号 `minioadmin / minioadmin123` |

Nacos `jeecg-dev.yaml` 的 `minio` 节点保存端点与凭据；应用启动时自动建桶并设置 `product/*` 只读策略。

## 第 6 步：一键启动与联调

装好中间件后，双击 `scripts/start-middleware.bat`（本机路径已预置）拉起未在运行的中间件，再双击 `scripts/start-backend.bat` 自动按 **System(7001) → Demo(7002) → Gateway(9999)** 顺序启动三个后端微服务（已打 jar 前提下）。也可在 IDEA 依次启动 `JeecgSystemCloudApplication` → `JeecgDemoCloudApplication` → `JeecgGatewayApplication`，VM 参数统一加 `-Dfile.encoding=UTF-8 -Dspring.profiles.active=dev -DMYSQL_PASSWORD=<本机MySQL密码>`。

> **启动顺序说明**：数据库模式网关从 Redis 键 `sys:cache:cloud:gateway_routes` 读路由，该键由 System 启动时写入。因此务必先启动 System 再启动 Gateway；若先开了 Gateway 导致 `/sys/**` 返回 404，重启一次 Gateway 即可。

前端执行：

```bash
cd jeecgboot-vue3
pnpm install
pnpm dev
```

登录 `http://localhost:3100`（zhangsan / ceshi / lisi / wangwu，密码均为 admin123，admin 仅用于系统管理），可看到按「商品与营销」「订单与交易」「库存管理」「运维中心」分组的业务菜单。用 zhangsan 点击商品管理验证分页查询与 RBAC 按钮权限，用 ceshi 点击订单管理中的「创建订单」验证下单主链路；RabbitMQ 控制台应出现 `order.created.queue` / `order.dlx.queue`，消息被消费后 `ord_message_log` 会有一条 `CONSUMED` 记录（`OrderRabbitConfig` 已配置 `Jackson2JsonMessageConverter`，以 JSON 收发 `OrderCreatedEvent`）。

## 常见排障

- **服务启动报连不上 Nacos 配置**：确认第 4 步已导入 `jeecg.yaml` 与 `jeecg-dev.yaml` 到 `public` / `DEFAULT_GROUP`。
- **报 Access denied for root**：启动时加 `-DMYSQL_PASSWORD=<本机密码>`，或把 Nacos 中 `spring.datasource.dynamic.datasource.master.password` 改为本机密码。
- **Nacos 闪退**：解压路径不能含中文和空格，必须用 `-m standalone`。
- **RabbitMQ 连不上**：确认 Erlang 版本匹配、`admin/admin123` 账号已创建、管理插件已启用。
- **xxl-job 执行器未注册**：确认 `jeecg-dev.yaml` 中 `xxljob.adminAddresses=http://127.0.0.1:9080`，且调度中心已启动。
- **PowerShell 下 java -jar 报找不到主类 `.profiles.active=dev`**：给 `-D` 参数加引号，如 `java "-Dfile.encoding=UTF-8" "-Dspring.profiles.active=dev" -jar xxx.jar`。
- **Nacos 报 `config is empty` / 拉不到配置**：确认服务端用的是仓库自带的 Nacos 3.2.2 而非 2.3.0，且已执行 `scripts/import-nacos-config.bat`。
- **Nacos 配置中文解析报 `MalformedInputException`**：JVM 默认 GBK 导致，Nacos 与微服务启动参数都加上 `-Dfile.encoding=UTF-8`，并删除 `C:\Users\<用户>\nacos\config` 下的旧缓存快照后重启。
- **网关 `/sys/login` 返回 404 但直连 7001 正常**：网关启动时 System 尚未把路由写入 Redis，重启 Gateway 即可。
- **Nacos 报 `jeecg-boot-nacos:8848` 连接失败**：根 `pom.xml` 默认 `config.server-addr` 已改为 `127.0.0.1:8848`，改过 pom 后需重新 package。
- **接口 403 无权限**：在「系统管理 → 角色管理」中为业务角色勾选「商品与营销」「订单与交易」「库存管理」「运维中心」下的菜单与按钮权限（`admin` 仅系统管理，不参与业务）。
- **3306 被占用**：直接使用本机已有 MySQL，不要重复安装，只导入 `sql/init.sql`。
