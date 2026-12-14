# KeyForge

**密码系统设计课程设计 · 选题 T4：最小化密钥管理服务与密码运算服务系统**

单人在 Spring Boot + React 上实现的最小 KMS 原型：SM4-GCM 信封加解密、SM2/SM3 签名验签、三层密钥包裹、三角色 RBAC、密钥生命周期（创建/吊销/销毁）与操作审计。

> 当前版本按“最小化”重新裁剪：只保留 T4 的 6 条基础要求。轮换/版本回溯、资源 ACL、配额、限流、双库审计链已移除。`docs/02`–`docs/10` 是裁剪前的设计稿，保留作报告素材，**与当前实现不一致**；以本 README 为准。

## 1. 范围

| T4 基础要求 | 实现 |
| --- | --- |
| 独立 KMS 原型，提供密钥创建、加解密、签名验签接口 | Spring Boot REST + React 控制台 |
| 内部密钥分层（根密钥保护数据密钥） | MK（文件注入）→ KEK（DB 中由 MK 包裹）→ DEK/SM2 私钥（DB 中由 KEK 包裹） |
| 权限控制（管理员、普通用户、审计员） | 三角色 RBAC；ADMIN 建密钥，USER 做运算，AUDITOR 只读审计 |
| 操作审计 | 单库 `audit_event` 追加记录：登录、密钥生命周期、每次运算 |
| 密钥以密文形式持久化；根密钥单独保管 | DB 只存包裹密文；MK 不落库、不入日志 |
| REST 暴露接口 | REST + OpenAPI（springdoc），统一 `problem+json` 错误 |

不在范围：密钥轮换/版本回溯、资源级 ACL、配额与限流、审计哈希链、Redis、双数据库、k6 性能测试、Testcontainers 集成测试。

## 2. 技术栈

| 层 | 选型 |
| --- | --- |
| 语言/构建 | Java 21 LTS、Maven Wrapper |
| 后端 | Spring Boot 4.2.0、Sa-Token 1.46.0（内存会话） |
| 国密原语 | Bouncy Castle `bcprov-jdk18on` 1.87（SM2/SM3/SM4、Argon2id） |
| 持久化 | MyBatis-Plus 3.5.19 + Flyway 12.11.0 |
| 数据库 | PostgreSQL 18.7（单库 `keyforge`） |
| 接口文档 | springdoc-openapi 3.2.1 |
| 前端 | React 19.3.1、TypeScript、Vite 8.4.2、Ant Design 6.7.3、TanStack Query、Axios |
| 前端质量 | Vitest、Testing Library、Biome |

## 3. 架构

```mermaid
flowchart LR
  B["React 控制台"] -->|"JSON + Bearer token"| A["Spring Boot + Sa-Token"]
  A --> K["密钥生命周期<br/>创建/吊销/销毁"]
  A --> C["密码运算<br/>SM4-GCM · SM2/SM3"]
  A --> AU["审计<br/>audit_event 追加写"]
  K --> PG[("PostgreSQL<br/>keyforge")]
  AU --> PG
  C --> BC["Bouncy Castle"]
  K --> MK[["MK 文件<br/>进程外注入"]]
```

数据表 4 张：`app_user`、`crypto_key`、`key_material`、`audit_event`（另有 `kek` 保存被 MK 包裹的 KEK）。

## 4. 运行

```bash
docker compose up -d                                   # PostgreSQL 18
scripts/init-secrets.sh                                # 首次：生成 32B MK（0600），不入 git
export KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD='Admin!Bootstrap9'
export SPRING_DATASOURCE_PASSWORD=keyforge_app_dev
export KEYFORGE_MIGRATION_PASSWORD=keyforge_migrator_dev
java -jar backend/target/keyforge-1.0.0-SNAPSHOT.jar   # :8080，需 JDK 21；Flyway 自动迁移

cd frontend && npm install && npm run dev              # :5173
```

构建后端：`cd backend && ./mvnw package`（`JAVA_HOME` 需指向 JDK 21）。

首次启动用 `KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD` 创建管理员（强制改密）。默认种子账号：

| 用户名 | 口令 | 角色 |
| --- | --- | --- |
| `alice` | `Alice!Dev2026` | USER |
| `auditor` | `Auditor!Dev2026` | AUDITOR |

可用 `KEYFORGE_SEED_USER` / `KEYFORGE_SEED_USER_PASSWORD` / `KEYFORGE_SEED_AUDITOR` / `KEYFORGE_SEED_AUDITOR_PASSWORD` 覆盖；账号只在不存在时创建。

## 5. 使用

1. 管理员登录 → 控制台创建 SM4 或 SM2 密钥（名称、用途）。
2. USER 登录 → 控制台选择密钥执行加密/解密或签名/验签；浏览器只接触信封与签名。
3. 管理员可吊销（立即拒绝运算）或销毁（删除包裹材料，不可恢复）密钥。
4. AUDITOR 登录 → 审计日志按动作过滤、查看事件详情。

口令策略：≥10 位，大小写/数字/符号至少三类，不含空格；改密与锁定会踢出该用户全部会话。

## 6. 接口

| 方法 | 路径 | 角色 |
| --- | --- | --- |
| POST | `/api/v1/auth/login` | 公开 |
| POST | `/api/v1/auth/change-password` | 已登录 |
| POST | `/api/v1/auth/logout` | 已登录 |
| GET | `/api/v1/keys` | 已登录 |
| POST | `/api/v1/keys` | ADMIN |
| POST | `/api/v1/keys/{id}/revoke` | ADMIN |
| POST | `/api/v1/keys/{id}/destroy` | ADMIN |
| POST | `/api/v1/crypto/encrypt` `/decrypt` `/sign` `/verify` | USER |
| GET | `/api/v1/crypto/public-keys/{keyId}` | 已登录 |
| GET | `/api/v1/audit/events`、`/events/{seq}` | AUDITOR |
| GET | `/health` | 公开 |

OpenAPI：`http://127.0.0.1:8080/swagger-ui.html`。

## 7. 测试

```bash
cd backend && ./mvnw test          # 单元：密码哈希、信封编解码、密码引擎
scripts/check-tests.sh             # tests/api 语法
KEYFORGE_ADMIN_PASSWORD='...' scripts/test-api.sh   # 端到端 smoke（需后端已启动）
cd frontend && npm test && npm run build
```

`tests/api/smoke.test.js` 覆盖：健康检查 → 三角色登录 → 建 SM4/SM2 密钥 → 加密/解密 → 签名/验签 → 篡改验签失败 → 吊销后拒绝 → 审计查询 → 销毁。

## 8. 安全说明

- MK 只以文件/环境注入，DB 只存被包裹的 KEK/DEK/SM2 私钥；接口从不返回密钥材料。
- 审计写与业务操作同库同事务，审计失败即回滚。
- 演示数据自行构造，不含真实个人信息；口令只出现在本地开发环境。

## 9. 许可证

课程设计代码默认不公开分发。第三方依赖遵循其原始许可证。
