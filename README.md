# KeyForge

**密码系统设计课程设计 · 最小化密钥管理服务与密码运算服务系统**

Spring Boot + PostgreSQL 实现的 KMS 原型：用户自助注册并管理自己的密钥，管理员管人、管算法、管额度并保留兜底权，审计员只读全量日志；业务系统可通过应用凭证接入 REST 接口使用已授权密钥。当前后端与前端实现为 v0.5（角色模型 + 接口接入）；前端技术栈为 React 19 + Tailwind CSS 4 + DaisyUI 5 + TanStack Router + Phosphor Icons。

## 1. 角色与权限

| 能力 | 用户 USER | 管理员 ADMIN | 审计员 AUDITOR |
| --- | --- | --- | --- |
| 注册 | 自助注册 | 系统预置，不可注册/创建 | 管理员创建 |
| 密钥归属 | 自建密钥归自己 | 可建自己的密钥 | 无 |
| 密钥使用（加密/解密/签名/验签） | 自己的密钥 | 任何人的密钥（代操作记 L3） | 无 |
| 轮换 / 切回旧版本 | 自己的密钥 | 任何人的密钥 | 无 |
| 吊销 / 销毁 / 调额度 | 自己的密钥（额度不超上限） | 任何人的密钥（可改上限） | 无 |
| 接口接入（应用/凭证/授权） | 自己的应用 | 自己的应用；可查看全部应用、停用/吊销他人应用与凭证（代操作记 L3） | 应用列表只读 |
| 账号封禁 / 解封 / 用户额度 | 无 | 有（不可封禁管理员；封禁即踢下线并冻结名下密钥） | 无 |
| 算法开关 | 无 | 全局开关 | 无 |
| 操作日志 | 只看与自己相关的（actorId 或 ownerId） | 全部，可条件查询 | 全部，可条件查询 |

规则细节：

- **算法关闭 = 全系统停用**：关闭 SM4-GCM 后，所有 SM4 密钥的运算都拒绝（管理员也一样）；轮换/吊销/销毁等管理动作仍允许；重新打开后恢复（已吊销/销毁/被冻结的除外）。
- **冻结**：用户被封禁（`BANNED` 或其他非 `ACTIVE` 状态），或其密钥算法被关闭时，密钥运算拒绝（`KF-2010` / `KF-2009`）；封禁对管理员也生效。
- **额度**：每把密钥有 `limit` 与管理员设定的 `cap`，用户只能在 cap 内调整 limit；另有每用户总额。扣减是数据库原子更新，并发不超卖。管理员代操作消耗密钥额度，不扣管理员个人额度。
- **限流**：按“调用主体 + 密钥”在进程内令牌桶实现，默认容量 20、每秒补 5；超限返回 429 + `Retry-After`。会话与限流状态都在进程内，重启后清空。
- **接口接入**：应用凭证格式为 `Authorization: Bearer kf_<accessKeyId>.<secret>`，Secret 只在创建时返回一次，数据库仅保存 SHA-256 哈希；每个应用最多 2 个 `ACTIVE` 凭证。应用凭证只能访问 `/api/v1/crypto/**`，且仅能操作授权给该应用、且权限匹配的密钥；审计记为 `actorRole=APP`，detail 带 `appId/appName/credentialId`。
- **审计分级**：L1 常规（登录、查询、公钥导出等）、L2 重要（注册、建钥、轮换、回滚、应用/凭证/授权写入等）、L3 高危（吊销、封禁、算法开关、管理员代操作、限流/配额拒绝、应用吊销等）、L4 严重（销毁、越权拒绝、连续登录失败锁定等）。审计事件存于同一 PostgreSQL 库的 `audit_event` 表，当前未实现哈希链/检查点。
- **状态与会话**：Sa-Token 会话保存在进程内，默认 2 小时；后端重启后旧令牌失效需重新登录。管理员账号首次启动按 `KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD` 创建，种子账号初始 `mustChangePassword=false`；管理员创建的 AUDITOR 首次登录强制改密。

## 2. 运行

```bash
docker compose up -d                                # 仅启动 PostgreSQL 18.7（单库 keyforge）
scripts/init-secrets.sh                             # 首次：生成 32B MK（0600）
export KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD='Admin!Bootstrap9'
export SPRING_DATASOURCE_PASSWORD=keyforge_app_dev
export KEYFORGE_MIGRATION_PASSWORD=keyforge_migrator_dev
java -jar backend/target/keyforge-1.0.0-SNAPSHOT.jar   # :8080，需 JDK 21；Flyway V1–V6
```

构建：`cd backend && ./mvnw package`。前端：`cd frontend && npm install && npm run dev`（Vite 开发服务器 `127.0.0.1:5173`，代理 `/api` 与 `/health` 到 `:8080`）。

## 3. 账号

| 账号 | 来源 | 初始口令 |
| --- | --- | --- |
| `admin` | 首次启动按 `KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD` 创建 | 随环境变量设置；初始不强制改密 |
| `alice` / `auditor` | 启动种子（`KEYFORGE_SEED_USER` / `KEYFORGE_SEED_AUDITOR`、对应 password），可置空关闭 | 默认 `Alice!Dev2026` / `Auditor!Dev2026` |
| 普通用户 | `POST /api/v1/auth/register` 自助注册 | 注册时设置 |
| 新审计员 | 管理员 `POST /api/v1/admin/users` | 首次登录强制改密（`KF-1003`） |

口令策略：≥10 位，大小写/数字/符号至少三类，不含空格，且不得等于用户名。用户名 3–32 位字母、数字、`.`、`_`、`-`。连续登录失败 10 次后锁定 15 分钟（`KF-1004`）。

## 4. 接口

Base path `/api/v1`。

| 方法 | 路径 | 角色 |
| --- | --- | --- |
| POST | `/api/v1/auth/register` | 公开 |
| POST | `/api/v1/auth/login` | 公开（强制改密时返回 403 `KF-1003` + 临时 token/user） |
| POST | `/api/v1/auth/change-password` `/logout` | 已登录 |
| GET | `/api/v1/algorithms` | 已登录 |
| PUT | `/api/v1/admin/algorithms/{algorithm}` | ADMIN（SM4-GCM / SM2） |
| POST | `/api/v1/keys` | USER / ADMIN |
| GET | `/api/v1/keys` | 已登录（USER 仅自己） |
| GET | `/api/v1/keys/{id}/versions` | 属主 / ADMIN / AUDITOR |
| POST | `/api/v1/keys/{id}/rotate` `/rollback` `/revoke` `/destroy` | 属主 / ADMIN |
| PATCH | `/api/v1/keys/{id}/quota` | 属主（limit ≤ cap）/ ADMIN（可改 cap） |
| POST | `/api/v1/crypto/encrypt` `/decrypt` `/sign` `/verify` | 属主 / ADMIN / 应用凭证（需 grant） |
| GET | `/api/v1/crypto/public-keys/{keyId}` | 已登录 / 应用凭证（需 VERIFY grant） |
| GET/POST | `/api/v1/apps` | USER（自己的）/ ADMIN / AUDITOR（只读 GET） |
| PATCH/DELETE | `/api/v1/apps/{id}` | 属主 / ADMIN（改他人应用、吊销记 L3） |
| POST | `/api/v1/apps/{id}/credentials` | 应用所有者；请求体 `{note?}`（≤200 字符） |
| PATCH | `/api/v1/apps/{id}/credentials/{credentialId}` | 属主 / ADMIN（代操作）；`{note}` 更新 ACTIVE 凭证备注 |
| DELETE | `/api/v1/apps/{id}/credentials/{credentialId}` | 属主 / ADMIN（吊销代操作） |
| PUT/DELETE | `/api/v1/apps/{id}/grants/{keyId}` | 应用所有者 |
| GET/POST | `/api/v1/admin/users`、`POST /admin/users/{id}/ban`、`/unban`、`PATCH /admin/users/{id}/quota` | ADMIN |
| GET | `/api/v1/audit/events`、`/audit/events/{seq}` | 已登录（USER 仅自己相关） |
| GET | `/health` | 公开 |

OpenAPI：`http://127.0.0.1:8080/swagger-ui.html`。

外部业务系统接入：控制台「接口接入」创建应用 → 生成凭证（只显示一次）→ 授权密钥与操作 → 调用 `/api/v1/crypto/*` 时携带 `Authorization: Bearer kf_<accessKeyId>.<secret>`。应用凭证只能访问 `/api/v1/crypto/**`，且权限必须是密钥用途的子集（`ENCRYPT` / `DECRYPT` / `SIGN` / `VERIFY`）；用户账号会话仍只用于控制台。

## 5. 测试

```bash
cd backend && ./mvnw test                 # 3 个测试类共 10 个单元测试（口令哈希 / 信封 / 密码引擎）
cd frontend && npm test                   # 4 个测试文件共 9 个 Vitest/RTL 测试（错误映射/base64/session/登录页）
KEYFORGE_ADMIN_PASSWORD='...' scripts/test-api.sh   # Node 内置 test runner：tests/api/smoke.test.js
cd tests/api && KEYFORGE_ADMIN_PASSWORD='...' node --test --test-concurrency=1 security.test.js  # 令牌/越权/锁定/篡改/应用接入
KEYFORGE_ADMIN_PASSWORD='...' node tests/api/concurrency.js  # 1/8/32/64 并发与配额超卖检查
```

`tests/api/concurrency.js` 默认每个 worker 15 次请求；测纯配额不超卖时用高限流启动后端：

```bash
KEYFORGE_RATE_LIMIT_CAPACITY=100000 KEYFORGE_RATE_LIMIT_REFILL=100000 java -jar ...
```

2026-12-24 在本机 WSL2 单实例（独立测试库 `keyforge_eval`）3 轮实测：64 并发吞吐 295–304 req/s、p95 266–303 ms（首轮含 JVM 冷启动，吞吐 278 req/s）；额度 10、100 并发 3 轮均成功恰好 10 次、无超卖。原始日志、JSON 与 CSV 见 `testdata/`（`testdata/README.md`）。该记录是特定环境实测值，不作为所有环境的保证。

## 6. 安全说明

- MK 只从文件读取（32 B Base64，建议 0600）；数据库只存被 MK 派生密钥包裹的 KEK 与由 KEK 包裹的密钥材料，接口不返回材料。
- 会话与限流在进程内，单实例演示适用；重启后令牌失效、限流桶重置。
- 审计与业务同库（`audit_event` 表），应用层只读查询、无删除接口；当前没有防篡改哈希链/外部检查点，数据库管理员可直接修改，属于已知局限。
- 演示数据自行构造，不含真实个人信息。
