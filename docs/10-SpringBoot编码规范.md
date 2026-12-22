# 10 Spring Boot 编码规范

> 版本 v0.6 · 2026-12-20 · 适用于 `backend/`（Spring Boot 4.2.0 / Java 21 / PostgreSQL 18.7 单库）与 `frontend/`（React 19 + TypeScript 7 + Vite 8 + Tailwind 4 + DaisyUI 5）。本规范描述当前仓库实际采用的约束，不引入未实现的技术栈。

## 10.1 不可协商项

1. 包根 `com.keyforge`；按 MVC 分层包组织：`controller`、`service`（接口）与 `service.impl`（实现类）、`mapper`、`pojo`（下分 `pojo.request`、`pojo.response`、`pojo.vo`、`pojo.meta`、`pojo.enums`、`pojo.entity`），配套 `security`、`common`、`config`、`annotation`、`aspect`。Controller → Service 接口 → ServiceImpl → Mapper → Pojo.Entity；Controller 返回 Pojo.VO。
2. 认证：**Sa-Token 1.46.0**（Boot4 starter，当前默认内存存储），禁止 Spring Security、JWT 或自建会话表；外部业务系统数据面使用应用凭证 `kf_<accessKeyId>.<secret>`，由 `DataPlaneAuthInterceptor` 处理。
3. 密码原语：只允许 Bouncy Castle 1.87（`bcprov-jdk18on`）；禁止自研或修改 SM2/SM3/SM4 轮函数、S 盒、曲线参数；Argon2id/HKDF 亦使用 BC。
4. 数据库：PostgreSQL 18.7 单库 `keyforge`；禁止 JPA/Hibernate、H2、运行时 DDL；schema 只通过 Flyway V1–V6 管理。
5. 密钥材料：只以 `byte[]` 存在于请求/解包作用域，`finally` 清零；禁止 `String` 保存密钥、禁止日志/DTO/异常/审计 detail 出现密钥材料、明文、token、Secret、完整信封或 MK。
6. 审计：业务代码不得直接写 `audit_event`，也不得在 Service 中手动调用 `AuditService.record` 写成功审计；成功审计用方法上的 `@AuditLog` 注解由 `AuditLogAspect` 统一记录，拒绝审计通过 `DeniedException(Denial)` + `GlobalExceptionHandler`（`REQUIRES_NEW`）。当前为单库审计，无哈希链/outbox/组提交；不要假称存在这些能力。
7. 事务：Controller 不开事务；应用服务 public 方法使用 `@Transactional`；密码运算在事务内外均须保证 `finally` 清零密钥与明文缓冲。
8. 配置：MK、口令、数据库连接串不得硬编码；使用文件/环境变量绑定到 `KeyForgeProperties`。

## 10.2 包结构与目录

```text
backend/src/main/java/com/keyforge/
├── KeyForgeApplication.java        // @SpringBootApplication(exclude = DataSourceAutoConfiguration)
├── controller/                     // AuthController, KeyController, CryptoController, AuditController,
│                                   // UserAdminController, AlgorithmController, AppController, HealthController
├── service/                        // AuthService, KeyLifecycleService, KeyHierarchyService, CryptoService,
│                                   // AuditService, UserAdminService, AlgorithmPolicyService, AppService,
│                                   // AppAccessService（仅接口）
│   └── impl/                       // *ServiceImpl, CryptoEngine, EnvelopeCodec, RandomSource,
│                                   // RateLimiter, UserVOMapper
├── annotation/                     // AuditLog：成功审计声明式注解
├── aspect/                         // AuditLogAspect（@Around 切面）、AuditExpressionSupport（SpEL 辅助）
├── mapper/                         // UserMapper, KeyMapper, KeyVersionMapper, KekMapper, AuditEventMapper,
│                                   // AlgorithmPolicyMapper, AppMapper, AppCredentialMapper, AppGrantMapper
├── pojo/                           // 接口契约 DTO，全部放入以下子包
│   ├── request/                    // *Request：CreateKeyRequest, EncryptRequest, CreateAppRequest 等
│   ├── response/                   // *Response：KeyResponse, EncryptResponse, LoginResponse 等
│   ├── vo/                         // AlgorithmVO, AppVO, AuditEventVO, CredentialVO, GrantVO,
│   │                               // KeyVO, KeyVersionVO, PublicKeyVO, UserVO
│   ├── meta/                       // CryptoMeta, SignMeta
│   ├── enums/                      // AuditLevel
│   └── entity/                     // UserRow, KeyRow, KeyVersionRow, KekRow, AuditEventRow,
│                                   // AlgorithmPolicyRow, AppRow, AppCredentialRow, AppGrantRow
├── security/                       // ActorProvider, PasswordHasher, StpInterfaceImpl, MasterKeyProvider,
│                                   // MustChangePasswordInterceptor, DataPlaneAuthInterceptor
├── common/                         // Actor, ApiException, ApiProblem, ErrorCode, Denial,
│                                   // DeniedException, PageResponse, RequestContext, RequestIdFilter,
│                                   // RateLimitException
└── config/                         // KeyForgeProperties, DataSourceConfig, BusinessPersistenceConfig,
                                    // WebConfig, StartupInitializer, GlobalExceptionHandler, TimeConfig,
                                    // UuidTypeHandler
```

前端目录 `frontend/src/`：`api/`、`components/`、`lib/`、`pages/`、`auth.tsx`、`main.tsx`、`router.tsx`、`styles.css`、`test/`。

规则：**按 MVC 分层**；`service` 根包只放 Service 接口，`service.impl` 放 `@Service` 实现类与实现辅助组件；Controller 只做 HTTP 映射/校验/调用 Service 接口；业务与事务在 ServiceImpl；SQL 与 MyBatis 接口在 Mapper；`pojo` 根目录不直接放文件，接口请求 DTO 放 `pojo.request`，响应 DTO 放 `pojo.response`，对外返回的 VO 放 `pojo.vo`，运算元数据放 `pojo.meta`，枚举放 `pojo.enums`，数据库行对象放 `pojo.entity`。禁止按业务 feature 混放 controller/service/mapper。跨域协作通过 Service 接口（如 `CryptoService → AppAccessService`、`KeyHierarchyService`、`AlgorithmPolicyService`、`AuditService`）。Mapper 只由 ServiceImpl 使用。

### 10.2.1 资源与测试目录

```text
backend/src/main/resources/
├── application.yml
├── db/migration/keyforge/V1__business_schema.sql … V5__app_access.sql
└── mapper/KeyMapper.xml                 // 仅动态列表查询（pageAll/countAll）使用 XML

backend/src/test/java/com/keyforge/
├── TestProperties.java
├── security/PasswordHasherTest.java
└── service/impl/{CryptoEngineTest,EnvelopeCodecTest}.java

frontend/src/
├── api/{index.ts,types.ts,errors.ts,errors.test.ts}
├── lib/{base64.ts,format.ts,labels.ts,session.ts,validation.ts,*.test.ts}
├── pages/*.tsx + LoginPage.test.tsx
└── test/setup.ts
```

### 10.2.2 仓库目录

```text
keyforge/
├── backend/                 # Spring Boot 应用（Java 包结构见 10.2）
├── frontend/                # React 19 + Tailwind 4 + DaisyUI 5 + TanStack Router
├── docs/                    # 01–10 编号文档
├── design/tokens.json       # 设计令牌
├── prototype/               # 历史静态原型（已归档，线上实现见 frontend）
├── scripts/                 # init-secrets.sh、init-db.sh、test-api.sh、check-tests.sh
├── tests/api/               # Node smoke.test.js、concurrency.js、README.md
├── docker-compose.yml       # 仅 PostgreSQL 18.7
└── README.md
```

`secrets/`、`data/`、`pgdata/`、`redisdata/`、`target/`、`node_modules/`、`dist/`、`.idea/`、`.env` 不入库（见 `.gitignore`）。

## 10.3 分层规则

| 层 | 允许 | 禁止 |
| --- | --- | --- |
| Controller | `@RestController`、参数 `@Valid`、调用应用服务、返回 DTO、响应状态码 | 业务判断、事务、直接注入 Mapper/DataSource、密码运算 |
| Application Service | 用例编排、`@Transactional`、角色/归属/授权/配额/限流调用、`@AuditLog` 声明成功审计 | HTTP 类型、返回 JPA Entity、在控制器中执行业务规则、手动写审计 |
| Row/领域对象 | 显式字段、getter/setter、状态计算（`KeyLifecycleService.toVO`） | Spring 注解、数据库访问、密钥材料落入 `String` |
| Mapper | SQL/CRUD、行锁、条件更新、动态条件 | 业务规则、审计判定；禁止 `${}` 拼接客户端输入 |
| Crypto/Envelope | SM4/SM2 运算、`KFEN`/`KFWRAP` 编解码、清零 | 依赖 Controller、返回/记录材料 |
| Audit | `AuditLogAspect` 解析 `@AuditLog` 并调用唯一写入口 `AuditService`、拒绝记录、查询与可见性过滤 | 业务服务直接写 `audit_event`、Service 中手写 `AuditService.record` |

`RequestContext`/MDC 保存 requestId 与 clientIp；业务服务不注入 `HttpServletRequest`。

## 10.4 命名

- 类 `PascalCase`；接口不加 `I`；实现类可用 `DefaultXxx` 或直接具体类（当前项目多为具体 Service 类）。
- 方法动词开头（`create`、`rotate`、`rollback`、`verify`、`authenticate`）；布尔 `is/has/can`。
- 包全小写；数据库表/列 `snake_case`；JSON/Java `camelCase`。
- 错误码枚举 `ErrorCode` 维护（`KF-1001`…`KF-5001`），禁止代码中散落错误字符串除测试断言/映射表。
- 测试类 `<Unit>Test`；测试名可用行为描述，不强制历史编号前缀（追踪编号见 `docs/07`）。
- 常量 `UPPER_SNAKE`；时间变量带单位（`sessionSeconds`、`maxPayloadBytes`）。

## 10.5 Controller 与 DTO

- `@RestController` + `@RequestMapping` 主路径 `/api/v1/...`；部分控制器同时保留根别名以兼容测试/历史调用，新增接口统一使用 `/api/v1`。
- 请求/响应一律 `record`（`dto/` 包）；禁止暴露 Row/实体。
- 使用 Jakarta Validation（`@NotBlank`、`@NotEmpty`、`@NotNull`、`@Size`、`@Min`）；复杂规则（口令策略、用途/算法匹配、原因长度、UUID/所属关系）在 Service 中校验。
- 创建成功 201，无内容 204，其余按 `docs/02`；错误由 `@RestControllerAdvice` 统一转 `application/problem+json`。
- 分页参数 `page/size` 在服务中 clamp（size 最大 200）；不把客户端字符串直接拼入 SQL；`KeyMapper.xml` 只使用 `<if>` 绑定参数。

## 10.6 Service 与事务

- `@Transactional` 只放在 public 应用服务方法；Controller 不开事务。
- 密钥生命周期写操作（rotate/rollback/revoke/destroy/quota）先 `keyMapper.lockById`（`SELECT ... FROM crypto_key WHERE id = ? FOR UPDATE`）再校验状态并更新。
- 配额扣减用条件 UPDATE（`KeyMapper.consumeQuota`、`UserMapper.consumeQuota`），不做先查后写。
- 审计同库：业务成功记录与业务更新同事务；拒绝记录通过 `AuditService.recordDenied` 的 `REQUIRES_NEW` 单独提交，避免随业务回滚丢失。不要引入与当前实现不符的 outbox/双库事务。
- 密码运算在 `CryptoService` 中处理解锁/密钥清零；`finally` 清零明文、AAD、解包 DEK/私钥与中间字节。注意：事务内执行密码运算是当前简化实现，不宣称“密码运算绝不持有数据库事务”。

## 10.7 持久化（MyBatis-Plus + Spring JDBC 事务）

- 使用 `mybatis-plus-spring-boot4-starter` 提供的 `MybatisSqlSessionFactoryBean`，但当前 Mapper 以 MyBatis 注解（`@Select/@Insert/@Update/@Delete`）与 `KeyMapper.xml` 为主，**不使用** `BaseMapper`/`IService`/`@TableName`/`@Version` 或 `OptimisticLockerInnerInterceptor`。
- `BusinessPersistenceConfig` 开启 `mapUnderscoreToCamelCase`，注册 `UuidTypeHandler` 处理 UUID 参数/结果；`KeyMapper` 动态查询在 `mapper/KeyMapper.xml`。
- 分页在 Service 中 clamp `page/size`，SQL `LIMIT #{limit} OFFSET #{offset}`；排序字段固定，不接受客户端排序字段。
- 二进制密钥材料映射 `BYTEA`/`byte[]`；不得映射为 `String`；日志不得打印含密钥材料的 SQL 参数。
- 数据库使用 PostgreSQL 单库；`DataSourceConfig` 创建 `HikariDataSource`（池最大 10，最小空闲 1，连接超时 3s）并配置 `DataSourceTransactionManager`；Flyway 使用独立迁移账号编程式迁移 `db/migration/keyforge`（`spring.flyway.enabled=false` 避免自动配置冲突）。
- 不引入 JPA/Hibernate、`ddl-auto`、运行时建表、H2 或数据库触发器。迁移文件只前进，不修改已提交的 V1–V6。
- 时间统一 `Instant`/`TIMESTAMPTZ`；业务时间通过注入 `Clock`（`TimeConfig.clock()`）获取，避免 `Instant.now()` 散落。

## 10.8 密码与密钥

- 只通过 `CryptoEngine` / `EnvelopeCodec` / `KeyHierarchyService` / `MasterKeyProvider` 使用 BC；Service 不直接调用 `Cipher.getInstance`/`Signature.getInstance`（`KeyHierarchyService` 负责 SM4-GCM 包裹与解包，允许直接使用 BC JCA `Cipher` 实现该职责）。
- 材料解包后必须在 `finally` 中 `Arrays.fill(..., (byte) 0)`；异常路径同样清零；不得将明文/密钥拼进异常消息。
- 信封先校验长度上限与结构再分配/解密；`ctLen` 上限来自 `KEYFORGE_MAX_PAYLOAD_BYTES`；禁止宽松解析。
- 随机数只来自 JCA `SecureRandom`（通过 `RandomSource`、`KeyHierarchyService` 的 SM2 密钥生成或 `AppService` 的凭证随机生成）；禁止 `Math.random`、时间戳、UUID 作为密钥/Secret。
- DTO、日志、异常、审计 detail 不得出现密钥材料、明文、token、Secret、完整信封；应用凭证仅记录 `accessKeyId`/`secretHint`，不记录 token。
- 新增算法/格式属于需求变更，必须同步修改 `docs/01`/`docs/02`/`docs/03`/`docs/04` 与测试。

## 10.9 Sa-Token 与授权

- 登录流程：`AuthService.login` 校验 Argon2id/状态/锁定 → 清零失败计数 → `StpUtil.login(userId)` → 若 `mustChangePassword` 抛出带 token/user 的 `KF-1003`；否则返回 `LoginResponse`。
- 端点权限：`@SaCheckRole("ADMIN")` 用于管理类控制器（`UserAdminController`、`AlgorithmController.update`）；角色从 `StpInterfaceImpl` 读取 `app_user`（仅 ACTIVE 返回角色）；资源归属与用途/应用 grant 在 Service 中判定，不能只靠注解。
- `WebConfig` 注册拦截器：
  - `SaInterceptor` 校验 `/ **`（除公开路径与 `/crypto/**`）；
  - `MustChangePasswordInterceptor` 除登录/注册/改密/登出与 `/crypto/**` 外检查强制改密；
  - `DataPlaneAuthInterceptor` 仅挂载 `/api/v1/crypto/**`、`/crypto/**`，识别 `Bearer kf_...` 应用凭证或回退 Sa-Token 会话 + 强制改密检查。
- 禁止在 Controller 中手写 `StpUtil.hasRole` 后用 `return` 放行；未授权资源统一 404 `KF-2002`，角色不符 403 `KF-2001`。
- 改密、封禁踢出用户全部会话（`StpUtil.kickout/logout(userId)`）；应用/凭证/密钥状态每次请求实时查库，不引入缓存。
- 禁止把角色/权限写入 token 或前端作为授权依据；前端隐藏按钮只是体验，后端必须独立判定。

## 10.10 异常与错误响应

- 业务异常抛 `ApiException(ErrorCode[, detail])`；需要记录拒绝时抛 `DeniedException(..., Denial)`（含 actor/level/action/resource/ownerId/adminOverride/errorCode/detail）。
- `ErrorCode` 枚举同时携带 code、HTTP status、默认 detail，与 `docs/02` 2.6.7 一致：`KF-1001`–`KF-1005`、`KF-2001/2002/2003/2007/2008/2009/2010`、`KF-3001`–`KF-3004`、`KF-5001`。
- `GlobalExceptionHandler`：`ApiException` → problem；`DeniedException` 先 `auditService.recordDenied`，若为 `RateLimitException` 额外返回 `Retry-After`；`NotLoginException` → 401 `KF-1002`；`NotRole/NotPermission` → 403 `KF-2001` 并尝试写审计；参数/JSON 错误 → 400 `KF-3001`；`DataAccessException`/未知异常 → 500 `KF-5001` 且只记日志。
- 响应为 `application/problem+json`，字段 `type/title/status/code/detail/requestId`；强制改密额外 `token/user`；错误体不包含堆栈、SQL、路径或内部类名。
- 禁止 `System.out`/`e.printStackTrace()`（测试与命令行工具除外）；统一 SLF4J 参数化日志。

## 10.11 日志与审计

- 日志使用 SLF4J；不记录口令、token、Authorization、Secret、密钥材料、明文、完整信封、MK。
- 成功审计统一通过 `@AuditLog` 注解声明在 Service 实现方法上，由 `AuditLogAspect` 在方法成功返回后解析 SpEL 并调用 `AuditService.record`；动作与级别约定见 `docs/03` 3.8。`@AuditLog` 支持 `action`、`level`、`resourceType`、`resourceId`、`ownerId`、`adminOverride`、`actor`、`detail`、`condition`；`adminOverride=true` 时等级至少提升为 L3。
- `AuditLogAspect` 通过 `@Order(Ordered.LOWEST_PRECEDENCE - 10)` 位于事务拦截器内层（`@EnableTransactionManagement(order = Ordered.LOWEST_PRECEDENCE - 100)`），保证成功审计与业务写入同事务。拒绝路径抛 `DeniedException(..., Denial)`（登录失败同样处理），由 `GlobalExceptionHandler` 调用 `recordDenied(Denial)` 以 `REQUIRES_NEW` 写入。
- 幂等/无变更路径通过 `@AuditLog(condition = ...)` 跳过重复审计（应用/凭证重复吊销）；`AuditExpressionSupport` 提供属主查询、越权判断、状态判断、Base64 字节数与授权权限列表等 SpEL 辅助。
- 应用调用成功审计由 `AuditLogAspect` 统一补充 `appId/appName/credentialId`；应用管理操作审计 detail 记录 `appId/accessKeyId/secretHint/permissions` 等非敏感字段，不记录 Secret、token、备注正文、密钥材料或明文。

## 10.12 配置

- 使用 `@ConfigurationProperties(prefix = "keyforge")` 的 `KeyForgeProperties`；新增配置项同步更新 `application.yml`、`docs/02` 2.10、README。
- `application.yml` 只放非敏感默认值；数据库/MK/口令从环境变量/文件注入（`KEYFORGE_MASTER_KEY_FILE`、`KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD`、`SPRING_DATASOURCE_*`、`KEYFORGE_MIGRATION_*` 等）。
- 当前没有多 profile 的复杂分支逻辑；不要承诺未实现的 profile 开关（如审计关闭、限流关闭、prod 守卫）。限流参数、登录锁定参数、默认额度可经环境变量配置。
- `springdoc` 提供 Swagger/OpenAPI（`/swagger-ui.html`）；生产部署需限制其暴露范围。

## 10.13 缓存/会话/限流

- 当前无 Redis/外部缓存；Sa-Token 默认内存存储会话，重启丢失；`RateLimiter` 使用进程内 `ConcurrentHashMap` 令牌桶。
- 若未来引入外部会话/限流/缓存，需先更新架构文档与 `docs/01` 范围，再实现失败关闭策略；不得把 DB 中的密钥状态缓存成可越过吊销/封禁的权威来源。
- 权威状态始终来自 PostgreSQL：密钥/版本/用户/应用/凭证状态每次请求查询。

## 10.14 测试

- 后端使用 JUnit Jupiter（Spring Boot 4.2.0 BOM 管理）；现有 3 个单元测试类共 10 个测试，不启动 Spring 上下文；密码/信封/引擎逻辑隔离测试。
- 前端使用 Vitest + jsdom + @testing-library/react；测试文件与被测模块同目录 `*.test.ts(x)`；现有 `errors.test.ts`、`base64.test.ts`、`session.test.ts`、`LoginPage.test.tsx`。
- API 验收使用 Node 内置 test runner（`tests/api/smoke.test.js`，`scripts/test-api.sh` 串行运行）与并发脚本 `tests/api/concurrency.js`；测试数据使用随机后缀，密钥清理销毁，不删除审计。
- 时间相关逻辑尽量通过 `Clock` 或配置注入；测试不依赖执行顺序；不写 `Thread.sleep` 等待；不把 `@Disabled` 长期留在主分支；新增行为优先补测试。
- 当前**未引入** Testcontainers/MockMvc 集成测试/Playwright/k6；不要引用不存在的测试类或脚本。测试用例编号与需求追踪见 `docs/07`。

## 10.15 代码风格

- 后端：4 空格缩进、UTF-8、LF、约 120 列（`.editorconfig`）；构造器注入、字段 `final`；DTO/请求响应使用 `record`；Row 类显式 getter/setter；不使用 Lombok。
- 前端：Biome 格式化/检查（`npm run check`）；TypeScript strict（以 `tsconfig.json` 为准）；函数组件 + hooks；与服务端一致的中文文案；图标使用 `@phosphor-icons/react`；样式使用 Tailwind/DaisyUI 语义类，不在组件中散落十六进制颜色（主题变量集中在 `styles.css`）。
- 显式 import，禁止 `import *`；删除未使用代码与死分支；优先 `record`、`switch` 表达式；业务时间使用注入 `Clock`。
- 异常仅用于异常路径；错误信息面向用户且不泄露内部细节。

## 10.16 禁止清单

- Spring Security / JWT / 自建会话表；把应用凭证用于控制面接口；把会话 token 用于应用数据面协议。
- JPA/Hibernate、H2、`ddl-auto`、运行时 DDL；修改已执行的 Flyway 迁移。
- 自研或修改国密算法实现、S 盒、轮函数、曲线参数。
- 明文密钥/私钥落盘、存 `String`、入日志/DTO/异常/审计；打印 token、Secret、明文、完整信封、MK。
- Controller 开事务或注入 Mapper；业务代码直接写 `audit_event`。
- 硬编码口令/密钥/连接串；提交 `secrets/`、`data/`、`.env`。
- `System.out`/`printStackTrace`；吞异常；错误响应返回堆栈/SQL/内部类名。
- 前端隐藏按钮当作授权依据；前端持久化密钥材料或 Secret。
- 文档/答辩中声称未实现的能力（审计链、ACL、Redis、双库、HSM、独立应用额度等）。

## 10.17 评审清单

- [ ] 路径/状态码/错误码与 `docs/02` 及对应 Controller/DTO 一致。
- [ ] Controller 无业务逻辑、无事务、无 Row 直接返回。
- [ ] Service 权限/归属/用途/应用 grant 校验完整；不可见资源 404、角色不符 403。
- [ ] 密钥/明文/token/Secret 不出现在日志、DTO、异常、审计 detail；解锁材料在 `finally` 清零。
- [ ] 配额使用条件 UPDATE；生命周期使用行锁；无 Redis/缓存权威状态。
- [ ] 成功审计通过 `@AuditLog` + `AuditLogAspect` 统一写入，禁止 Service 手动调用 `AuditService.record`；拒绝记录通过 `DeniedException`/`GlobalExceptionHandler` 且不随业务回滚丢失。
- [ ] Flyway 迁移只新增；没有 JPA/运行时 DDL；Mapper XML 无 `${}` 拼接。
- [ ] 测试符合当前资产（单元/Vitest/API smoke/并发），没有引用不存在的测试或脚本。
- [ ] 新增配置/接口/文档变更已同步 docs、README 与 tests/api 说明。
- [ ] 前端通过 `npm run check`、`npm run build`、`npm test`；后端 `./mvnw test` 通过。

## 10.18 Definition of Done

一个后端/前端改动完成需同时满足：

1. 行为符合 `docs/01`/`docs/02`，范围外能力不偷偷加入或声称已有。
2. 对应的后端单元测试 / 前端 Vitest / API smoke（或明确记录的手工验证步骤）通过。
3. `cd backend && ./mvnw test`、`cd frontend && npm run check && npm test && npm run build` 通过（涉及语义变更时同步跑 smoke）。
4. 接口/字段/错误码/配置/数据模型文档（`docs/01`–`10` 相关章节与 `README.md`）已同步。
5. 权限、审计、错误处理与敏感材料清零路径已检查；无秘密、无 `System.out`、无未使用代码。
6. 性能/并发相关改动附复测命令与结果说明（注明环境），不以目标值冒充实测值。
