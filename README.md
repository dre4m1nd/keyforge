# KeyForge

**密码系统设计课程设计 · 选题 T4：最小化密钥管理服务与密码运算服务系统**

Spring Boot + PostgreSQL 实现的 KMS 原型：用户自助注册并管理自己的密钥，管理员管人、管算法、管额度并保留兜底权，审计员只读全量日志。后端为 v0.4 角色模型；**前端仍是旧角色界面，尚未迁移**。

## 1. 角色与权限

| 能力 | 用户 USER | 管理员 ADMIN | 审计员 AUDITOR |
| --- | --- | --- | --- |
| 注册 | 自助注册 | 系统预置，不可注册/创建 | 管理员创建 |
| 密钥归属 | 自建密钥归自己 | 可建自己的密钥 | 无 |
| 密钥使用（加密/解密/签名/验签） | 自己的密钥 | 任何人的密钥（代操作记 L3） | 无 |
| 轮换 / 切回旧版本 | 自己的密钥 | 任何人的密钥 | 无 |
| 吊销 / 销毁 / 调额度 | 自己的密钥（额度不超上限） | 任何人的密钥（可改上限） | 无 |
| 账号封禁 / 解封 | 无 | 有（封禁即踢下线并冻结名下密钥） | 无 |
| 算法开关 | 无 | 全局开关 | 无 |
| 操作日志 | 只看与自己相关的 | 全部，可条件查询 | 全部，可条件查询 |

规则细节：

- **算法关闭 = 全系统停用**：关闭 SM4-GCM 后，所有 SM4 密钥的运算都拒绝（管理员也一样）；轮换/吊销/销毁等管理动作仍允许；重新打开后恢复（已吊销/销毁/被冻结的除外）。
- **冻结**：用户被封禁，或其密钥算法被关闭时，密钥运算拒绝；封禁对管理员也生效。
- **额度**：每把密钥有 `limit` 与管理员设定的 `cap`，用户只能在 cap 内调整 limit；另有每用户总额。扣减是数据库原子更新，并发不超卖。
- **限流**：按“用户 + 密钥”进程内令牌桶，默认容量 20、每秒补 5；超限返回 429 + `Retry-After`。
- **审计分级**：L1 常规（登录、查询、导出公钥）、L2 重要（注册、建钥、轮换、切回、自助调额）、L3 高危（吊销、封禁、算法开关、管理员代操作、限流/配额拒绝）、L4 严重（销毁、越权、连续登录失败锁定）。

## 2. 运行

```bash
docker compose up -d                                # PostgreSQL 18（单库）
scripts/init-secrets.sh                             # 首次：生成 32B MK（0600）
export KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD='Admin!Bootstrap9'
export SPRING_DATASOURCE_PASSWORD=keyforge_app_dev
export KEYFORGE_MIGRATION_PASSWORD=keyforge_migrator_dev
java -jar backend/target/keyforge-1.0.0-SNAPSHOT.jar   # :8080，需 JDK 21；Flyway V1-V4
```

构建：`cd backend && ./mvnw package`。前端：`cd frontend && npm install && npm run dev`（界面尚未适配新接口）。

## 3. 账号

| 账号 | 来源 | 初始口令 |
| --- | --- | --- |
| `admin` | 首次启动按 `KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD` 创建 | 首次登录强制改密 |
| `alice` / `auditor` | 启动种子（`KEYFORGE_SEED_*`），可置空关闭 | 配置值 |
| 普通用户 | `POST /api/v1/auth/register` 自助注册 | 注册时设置 |
| 新审计员 | 管理员 `POST /api/v1/admin/users` | 首次登录强制改密 |

口令策略：≥10 位，大小写/数字/符号至少三类，不含空格。用户名 3–32 位字母、数字、`.`、`_`、`-`。

## 4. 接口

| 方法 | 路径 | 角色 |
| --- | --- | --- |
| POST | `/api/v1/auth/register` | 公开 |
| POST | `/api/v1/auth/login` `/change-password` `/logout` | 公开 / 已登录 |
| GET | `/api/v1/algorithms` | 已登录 |
| PUT | `/api/v1/admin/algorithms/{algorithm}` | ADMIN |
| POST | `/api/v1/keys` | USER / ADMIN |
| GET | `/api/v1/keys` | 已登录（USER 仅自己） |
| GET | `/api/v1/keys/{id}/versions` | 已登录（USER 仅自己） |
| POST | `/api/v1/keys/{id}/rotate` `/rollback` `/revoke` `/destroy` | 属主 / ADMIN |
| PATCH | `/api/v1/keys/{id}/quota` | 属主（≤cap）/ ADMIN |
| POST | `/api/v1/crypto/encrypt` `/decrypt` `/sign` `/verify` | 属主 / ADMIN |
| GET | `/api/v1/crypto/public-keys/{keyId}` | 已登录 |
| GET | `/api/v1/admin/users`、`POST /admin/users`、`/users/{id}/ban`、`/unban`、`PATCH /users/{id}/quota` | ADMIN |
| GET | `/api/v1/audit/events`、`/audit/events/{seq}` | 已登录（USER 仅自己相关） |
| GET | `/health` | 公开 |

OpenAPI：`http://127.0.0.1:8080/swagger-ui.html`。

## 5. 测试

```bash
cd backend && ./mvnw test                 # 密码哈希 / 信封 / 密码引擎
KEYFORGE_ADMIN_PASSWORD='...' scripts/test-api.sh   # 端到端 smoke
KEYFORGE_ADMIN_PASSWORD='...' node tests/api/concurrency.js  # 1/8/32/64 并发
```

并发脚本默认每个 worker 15 次请求；测纯配额不超卖时用高限流启动后端：

```bash
KEYFORGE_RATE_LIMIT_CAPACITY=100000 KEYFORGE_RATE_LIMIT_REFILL=100000 java -jar ...
```

2026-12-14 实测（本机，单实例，64 并发）：吞吐 69 → 290 req/s，p95 17 → 278 ms；配额 10 次上限、100 并发，成功恰好 10 次、无超卖。

## 6. 安全说明

- MK 只从文件/环境注入；数据库只存被 KEK 包裹的密钥材料，接口不返回材料。
- 审计与业务同库；拒绝事件在事务回滚后单独落库。
- 演示数据自行构造，不含真实个人信息。
