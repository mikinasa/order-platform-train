# Git 管理手册（老师版 + 学生版）

## 一、核心原则

1. **`main` 只放脚手架和公共修复，不放每日参考答案**。参考实现放 `solution/day-N` 分支，讲评时再公开，避免学生直接拿答案。
2. **学生永远不直接推 `main`**：平台开启分支保护（禁止直接 push、禁止强推、PR 需老师批准）。
3. **推荐私有仓库 + Fork 模式**：学生从自己 Fork 提 PR，主仓库零误操作风险。
4. **学生在一个分支上从 Day1 做到 Day8**，保留完整 commit 历史，便于评分与回看。

## 二、分支模型

| 分支 / Tag | 维护者 | 用途 |
| --- | --- | --- |
| `main` | 老师 | 脚手架基线 + 公共修复，受保护，始终可编译 |
| `scaffold-v1` | 老师 | 开班基线 tag |
| `solution/day-1` … `solution/day-8` | 老师 | 每日参考实现，讲评时公开，不并入 `main` |
| `dev/<姓名>` | 学生 | 个人开发分支 |
| `submit/<姓名>/day-N` | 学生（可选） | 每日快照 tag，便于按天打分 |

## 三、老师：开班前配置

```bash
git init -b main
git add . && git commit -m "chore: 初始化 JeecgBoot 实训脚手架"
git remote add origin <你的仓库地址>
git push -u origin main
git tag scaffold-v1 && git push origin scaffold-v1

# 准备某天参考实现（独立分支，讲评前不入 main）
git checkout -b solution/day-1
# ...编写当日参考代码...
git add . && git commit -m "solution: day-1 代码生成器与按钮权限"
git push -u origin solution/day-1
git checkout main
```

平台设置：仓库设为**私有**；保护 `main`（禁止直接推送、禁止强推、PR 需老师批准）；开启 PR 模板要求填写「今日完成 / 验收结果 / 卡点」。

## 四、老师：每日节奏

| 时点 | 操作 |
| --- | --- |
| 上午 | 发当日任务卡，说明验收标准 |
| 下午 | 学生 push 当天进度，群里报「分支名 + 验收项截图」 |
| 傍晚 | 抽查 `git diff` 与 commit 记录，现场演示验收；讲评时放出 `solution/day-N` |

批改常用命令：

```bash
git fetch origin
git log --oneline main..dev/张三
git diff main..dev/张三 --stat
git diff main..dev/张三 -- jeecg-boot/jeecg-boot-module/jeecg-module-order/
```

JeecgBoot 体量较大，公共文件（`pom.xml`、`sql/`、`jeecg-dev.yaml`、`jeecg-gateway-router.json`）改动前必须在群里说明，避免合并冲突。

## 五、学生：操作流程（Fork 模式）

```bash
git clone <自己Fork的仓库地址>
cd JeecgBoot
git remote add upstream <老师仓库地址>

git checkout -b dev/张三
git push -u origin dev/张三

# 每天开工同步老师的公共修复
git fetch upstream && git merge upstream/main

# 每天收工提交
git add . && git commit -m "feat(day-2): 生成商品管理页面并配置按钮权限"
git push

# 每日快照（可选）
git tag submit/张三/day-2 && git push origin --tags

# 提 PR 给老师仓库 main，标题：[Day8] 张三 - 订单履约平台
```

## 六、提交信息约定

格式 `<type>(<范围>): <描述>`，例如 `feat(order): 下单接口接入幂等令牌`、`fix(mq): 消费端手动ACK避免消息丢失`。禁止 `update`、`111` 这类无意义信息。

## 七、常见问题

- **冲突**：只可能出现在公共文件，先同步 `upstream/main` 再逐处解决，不确定就找老师，不要强推。
- **回退未推送提交**：`git reflog` 找到目标 commit，再 `git reset --hard <commit>`。
- **回退已推送提交**：用 `git revert <commit>`，不要改写已共享历史。
- **密码不要提交**：`sql/init.sql` 不含密码；学生本机 MySQL 密码用 `-DMYSQL_PASSWORD` 传入，不要写进 Nacos 配置文件提交。
- **每天必须可编译**：提交前跑 `mvn -DskipTests compile`，JeecgBoot 模块多，宁可功能少，也不要代码连续两天编译不过。
