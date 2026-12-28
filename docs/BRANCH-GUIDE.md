# Git 分支管理手册（2 周订单履约实训）

## 分支模型

| 分支 | 维护者 | 用途 |
| --- | --- | --- |
| `main` | 老师 | **学员起点基座**：可启动的瘦身后平台 + 空业务骨架 + TODO 入口 + 任务卡，受保护，不允许学生直接推送 |
| `prd` | 老师 | **完整参考项目**：状态机、库存流水、Redis 缓存与 Lua、RabbitMQ 可靠消息与本地消息表、xxl-job 三个真实任务、单测与完整前端页面，用于演示与对照 |
| `dev/<姓名>` | 学员 | 个人开发分支，从 `main` 切出，每天提交可编译增量 |

## 学员操作流程

```bash
# 1. 克隆老师仓库并切出个人分支
git clone git@github.com:mikinasa/order-platform-train.git
cd order-platform-train
git checkout -b dev/张三
git push -u origin dev/张三

# 2. 每天开工同步基座公共修复
git fetch origin && git merge origin/main

# 3. 对照完整实现（只看、不合入个人分支）
git fetch origin
git diff origin/main..origin/prd --stat
git show origin/prd:jeecg-boot/jeecg-boot-module/jeecg-module-order/src/main/java/org/jeecg/modules/order/service/impl/OrdOrderServiceImpl.java

# 4. 每天收工提交并留验收证据
git add . && git commit -m "feat(day-3): 实现订单状态机与库存流水"
git push
```

## 老师批改与演示

```bash
git log --oneline origin/main..origin/dev/张三
git diff origin/main..origin/dev/张三 --stat
# 演示完整功能时切换 prd 分支
git checkout prd
```

## 提交信息约定

`<type>(<范围>): <描述>`，例如 `feat(order): 下单接口接入幂等令牌`、`fix(mq): 消费端手动ACK避免消息丢失`。禁止 `update`、`111` 这类无意义信息。

## 提交前门禁

1. `mvn -DskipTests compile` 通过
2. `pnpm build` 通过
3. 新增接口同步 `docs/API-CONTRACT.md` 与 `sys_permission`，并清 Redis `shiro:cache:*authorizationCache*`
4. 每轮验收保留接口返回、数据库记录与 MQ/Redis/xxl-job 日志片段
