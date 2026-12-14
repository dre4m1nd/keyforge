# KeyForge

**密码系统设计课程设计 · 选题 T4：最小化密钥管理服务与密码运算服务系统**

单人在 Spring Boot + React 上实现的 KMS 原型：SM2/SM3/SM4 密钥全生命周期管理、信封加密、签名验签、RBAC + 资源 ACL、配额与限流、双库防篡改审计。当前处于**需求冻结 + 验收测试先行（TDD 红）+ 前端原型评审**阶段，后端尚未实现。

> 编号约定：关键表格与图按文档章号编号（如表 1-3、图 2-1）；并入课程报告时按模板统一重排。

## 1. 目标与边界

| 课程五项要求 | 本设计交付 |
| --- | --- |
| 需求分析 | `docs/01`：场景、参与者、资产、STRIDE 威胁模型、FR/PR/SR/CR 可验证条目 |
| 功能单元设计 | `docs/03`：U1–U10 十类单元，含输入输出、接口、状态、异常与密钥使用约束 |
| 原型系统集成 | React 控制台 + Spring Boot REST 服务 + PostgreSQL 双库 + Redis，完整端到端业务流程 |
| 测试与评估 | `docs/04`：FT/ST/PT 用例矩阵、四组基线对照实验、k6 原始数据规范 |
| 文档与答辩 | `docs/01`–`07`、报告章节映射、答辩问答准备 |

**不做**：自研密码算法、HSM/安全芯片模拟、国密 TLS、证书/PKI、大文件流式加密、侧信道加固、生产级高可用。多实例部署仅完成认证/缓存基础，审计单写与主备切换不在范围。详见 `docs/01` 第 5 节。

## 2. 技术栈（编码启动时锁定精确版本）

| 层 | 选型 | 说明 |
| --- | --- | --- |
| 语言/构建 | Java 21 LTS、Maven Wrapper | 虚拟线程开启 |
| 后端 | Spring Boot 4.2.0、Sa-Token 1.46.0（Boot4 starter） | REST、会话认证、RBAC；无 Spring Security |
| 国密原语 | Bouncy Castle `bcprov-jdk18on` 1.87 | SM2/SM3/SM4、Argon2id、HKDF-SM3 |
| 持久化 | MyBatis-Plus 3.5.19（Boot4 starter）+ Flyway 12.11.0 | Mapper/XML、原子 SQL、schema 迁移 |
| 业务库 | PostgreSQL 18.7（库 `keyforge`，app/migrator 分角色） | 密钥元数据、配额、outbox |
| 审计库 | PostgreSQL 18.7（库 `keyforge_audit`，audit 角色只 INSERT/SELECT） | 只追加审计事件与校验点 |
| 会话/缓存/限流 | Redis 8.12.2 | Sa-Token 会话、密钥元数据缓存、Lua 令牌桶 |
| 接口文档 | springdoc-openapi 3.2.1 | OpenAPI 契约 |
| 前端 | React 19.3.1、TypeScript 7.0.2、Vite 8.4.2、Ant Design 6.7.3、React Router 7.18.7、TanStack Query 5.108.7、Axios 1.22 | 控制台；浏览器不接触任何密钥 |
| 前端质量 | Vitest 5.1.2、Testing Library 16.3.3、Biome 2.6.10 | 单元、组件、格式化/静态检查 |
| 功能测试 | JUnit Jupiter 6.1.3 + MockMvc、Testcontainers 2.0.5（PostgreSQL/Redis） | 单元/集成/契约；无需本机预装数据库 |
| 性能测试 | k6 1.8.3（Docker 镜像或二进制）、`openssl speed`、`perf` 辅助 | 固定场景、阈值、CSV/JSON 原始数据 |
| 运行依赖 | Docker Compose（PostgreSQL + Redis）、Node 24 LTS | 一键起依赖；前端产物打进 Spring Boot 静态资源 |

不使用 `bcprov` 之外的密码实现；算法原语全部来自库，自研部分为协议流程、密钥管理、审计链与工程防护（见 `docs/05` 第 9 节）。Sa-Token 负责会话与令牌，不作为"本人密码设计"成果。

## 3. 架构一页图

```mermaid
flowchart LR
  B["React 19 控制台"] -->|"JSON + Bearer token"| A["Spring Boot 4.2 + Sa-Token"]
  A --> P["策略与用量<br/>RBAC/ACL · 配额 · 限流"]
  A --> K["密钥生命周期<br/>创建/轮换/激活/吊销/销毁"]
  A --> C["密码运算<br/>SM4-GCM · SM2/SM3"]
  A --> AU["审计服务<br/>SM3 链 + HMAC-SM3"]
  K --> PG1[("PostgreSQL<br/>keyforge")]
  AU --> PG2[("PostgreSQL<br/>keyforge_audit")]
  A --> R[("Redis<br/>会话/缓存/令牌桶")]
  K --> MK[["MK 文件<br/>进程外注入"]]
  C --> BC["Bouncy Castle"]
```

密钥分层：`MK（文件注入，不落库）→ KEK（DB 中由 MK 包裹）→ DEK/SM2 私钥（DB 中由 KEK 包裹）`。任何接口不返回密钥明文。

## 4. 文档索引

| 文档 | 内容 | 对应周次 | 状态 |
| --- | --- | --- | --- |
| [docs/01-选题论证与需求规格.md](docs/01-选题论证与需求规格.md) | 选题论证、场景与资产、STRIDE、FR/PR/SR/CR、验收标准 | W1 | v0.2 |
| [docs/02-总体架构与接口设计.md](docs/02-总体架构与接口设计.md) | 架构、模块、REST API、数据模型、信封格式、状态机、配置 | W1 | v0.2 |
| [docs/03-功能单元详细设计.md](docs/03-功能单元详细设计.md) | U1–U10 单元设计、横切设计、单元测试映射 | W2 | v0.2 |
| [docs/04-测试与评估方案.md](docs/04-测试与评估方案.md) | 功能/安全/性能用例、基线对照、数据规范、工具边界 | W4 | v0.2 |
| [docs/05-合规与安全责任.md](docs/05-合规与安全责任.md) | 算法/密钥/数据三层合规、许可证、库能力与自研边界 | W1–W5 | v0.2 |
| [docs/06-实施计划与答辩准备.md](docs/06-实施计划与答辩准备.md) | 里程碑、WBS、风险、交付清单、报告映射、参考文献 | W1–W5 | v0.2 |
| [docs/07-需求基线与测试追踪.md](docs/07-需求基线与测试追踪.md) | 需求冻结、TDD 规则、FR/SR/PR → 测试追踪、红/绿门禁 | W1–W5 | v1.0 |
| [docs/08-前端原型说明.md](docs/08-前端原型说明.md) | 行为原型：页面地图、角色矩阵、字段/API 映射、评审问题 | W1–W2 | v0.1 |
| [docs/09-UI设计规范.md](docs/09-UI设计规范.md) | AntD 6 组件映射、令牌、角色/状态/交互、验收清单 | W1–W2 | v1.0 |
| [docs/10-SpringBoot编码规范.md](docs/10-SpringBoot编码规范.md) | 分层、事务、Sa-Token、持久化、密码、日志、测试、禁止项 | W1–W5 | v1.0 |

## 5. 关键决策

1. **国密优先、库优先**：SM2/SM3/SM4 全部由 Bouncy Castle 提供，不自创轮函数或 S 盒。
2. **三层密钥 + 信封加密**：MK 由环境/文件注入；KEK 由 MK 包裹；数据密钥由 KEK 包裹；DB 泄露不等于密钥泄露。
3. **自定义二进制信封**：4 字节魔数、16 字节 keyId、版本、用途、96-bit nonce、密文、128-bit tag；AAD 绑定除 nonce/tag 外的全部头字段，防拼接与截断。
4. **Sa-Token 会话**：令牌为 Redis 存储的不透明随机串，服务端可登出/踢人；改密、改角色、锁定即踢出全部会话；放弃无状态令牌，换取可撤销会话。
5. **双库审计 + 两阶段控制面**：业务库与审计库为两个 PostgreSQL 数据库、不同角色；控制面先写 INTENT 再执行、后写 RESULT；数据面组提交（≤10 ms）并等待审计确认后返回；SM3 链 + HMAC-SM3 使仅拿到 DB 的攻击者无法重算。
6. **Redis 承担三件事**：Sa-Token 会话、密钥/ACL 读缓存（显式失效）、Lua 令牌桶；配额仍由 PostgreSQL 条件更新保证不超卖。
7. **k6 + Testcontainers**：性能用 k6 场景化脚本与阈值，功能/集成用 Testcontainers 起 PostgreSQL/Redis；原始 CSV/JSON 入库。
8. **前端零密钥**：浏览器只接触元数据、密文信封与签名；令牌存内存 + `sessionStorage`。

## 6. 里程碑

| 周次 | 交付 | 通过条件 |
| --- | --- | --- |
| W1（教学 12 周） | `docs/01`、`docs/02`、仓库骨架 | 接口冻结、需求条目可追溯 |
| W2（13 周） | U1–U10 编码、单元测试、登录/密钥页 | 单元测试全绿、无明文密钥落盘 |
| W3（14 周） | 端到端联调、审计/运算台页面、一键运行 | 演示流程闭环、打包成功 |
| W4（15 周） | FT/ST/PT 执行、原始数据、中期答辩 | 数据与报告图表一致 |
| W5（16 周） | 报告书、答辩材料、个人小结 | 交付清单逐项勾选 |

## 7. 运行方式（占位，W2 实现后补全）

```bash
docker compose up -d            # PostgreSQL 18 + Redis 8
scripts/init-secrets.sh         # 生成 32B MK（0600），不进入 git
scripts/dev.sh                  # 后端 :8080 + 前端 :5173
scripts/build.sh                # 构建前端并打包为单一可运行 jar
scripts/run.sh                  # 启动打包产物
```

首次启动需要 `KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD`，该口令仅用于创建首个管理员并强制改密。集成测试由 Testcontainers 自动拉起数据库与 Redis，不依赖本机服务。

### 7.1 测试（TDD）

```bash
scripts/check-tests.sh          # 校验 tests/api 与 perf/k6 语法
scripts/test-api.sh             # 黑盒验收（需后端已启动 + 管理员口令）
scripts/perf.sh crypto          # k6 1.8.3，需先 seed 测试用户/密钥
```

`tests/api` 是零依赖的 Node 验收套件，测试名带 FT/ST 编号；当前为**预期红**。JUnit 单元/集成（含审计 DB 篡改、Redis/审计故障注入）在 W2 随 `backend/` 建立，追踪矩阵见 `docs/07`。

### 7.2 前端原型

```bash
cd prototype && python3 -m http.server 4173
# 打开 http://127.0.0.1:4173
```

静态可点击原型：登录/角色切换、概览、密钥列表/详情（轮换/回滚/吊销/销毁）、运算台、审计、用户管理。假数据、不连接后端；字段与角色边界见 `docs/08`。实现 React 19 + AntD 6 页面前先按此评审。

### 7.3 UI 设计规范

不使用 Figma 或任何外部设计工具。设计源 = **Ant Design 6 + `design/tokens.json` + `prototype/` 截图**。

- `design/tokens.json`：颜色/字体/间距/圆角/阴影，映射到 `ConfigProvider.theme`。
- `docs/09`：页面/组件到 AntD 6 的映射、角色矩阵、错误态、交互、验收清单。
- `prototype/` 与截图：布局与行为的可执行参考；实现时用 AntD 6 还原，不引入第二套设计系统。

### 7.4 后端编码规范

`docs/10` 是 `backend/` 的强制规范：包结构、Controller/Service/Mapper 分层、事务边界、Sa-Token 授权、MyBatis-Plus/Flyway、Redis Lua、密钥零化、日志脱敏、测试与禁止项。根目录 `.editorconfig` 固定 Java 4 空格/120 列、前端 2 空格、LF/UTF-8。

代码评审前逐项对照 `docs/10` 第 10.17 节；不满足即不合并。

## 8. 安全与合规摘要

- 遵守《密码法》《网络安全法》《数据安全法》《个人信息保护法》《商用密码管理条例》。
- 实验数据全部自行构造，不含真实个人信息；不对本系统之外的任何目标做扫描或攻击测试。
- 源码、日志、配置中不出现生产密钥；MK 只以文件/环境注入，测试密钥运行时生成。
- 第三方组件及许可证见 `docs/05` 第 7 节；重点：Sa-Token（Apache-2.0）、PostgreSQL License、Redis 8 三许可（RSALv2/SSPLv1/AGPLv3 择一）、k6（AGPL-3.0）。

## 9. 许可证

课程设计代码默认不公开分发。第三方依赖遵循其原始许可证，提交前逐项核对并在报告附录标注。
