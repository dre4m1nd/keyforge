# 10 Spring Boot 编码规范

> 版本 v1.0 · 2026-12-10 · 适用于 `backend/`（Spring Boot 4.2.0 / Java 21）
> 目的：把架构文档中的约束变成可审查的编码规则；不是通用 Spring 教程。

## 10.1 不可协商项

1. 包根：`com.keyforge`；应用类 `KeyForgeApplication`。
2. 认证：**Sa-Token 1.46.0**，禁止 Spring Security、JWT、自建会话。
3. 密码原语：只允许 Bouncy Castle 1.87；禁止自研/修改 SM2/SM3/SM4 轮函数、S 盒、参数。
4. 数据库：PostgreSQL 18.7；禁止 H2、JPA/Hibernate、运行时建表。
5. 密钥材料：只以 `byte[]` 存在于请求作用域；禁止 `String`、日志、DTO、异常消息。
6. 审计：业务代码不得直接写审计表，必须经 `AuditService`。
7. 事务：Controller 不开事务；密码运算不持有数据库事务。
8. 配置：密钥、口令、连接串不得硬编码；用环境变量/Compose secret + `@ConfigurationProperties`。

## 10.2 包结构

```text
src/main/java/com/keyforge/
├── KeyForgeApplication.java
├── common/                 // ApiException, ErrorCode, GlobalExceptionHandler,
│                           // RequestId, Clock, Base64, PageResponse
├── config/                 // DataSource, Redis, SaToken, CORS, OpenAPI, Jackson
├── auth/                   // 控制器 + 服务 + DTO 同一 feature
│   ├── AuthController.java
│   ├── AuthService.java
│   ├── PasswordHasher.java
│   ├── StpInterfaceImpl.java
│   └── dto/
├── keymgmt/
│   ├── KeyController.java
│   ├── KeyLifecycleService.java
│   ├── KeyHierarchyService.java
│   ├── KeyMapper.java / KeyVersionMapper.java / KeyAclMapper.java
│   ├── KeyMetaCache.java
│   └── dto/
├── crypto/
│   ├── CryptoController.java
│   ├── CryptoEngine.java
│   ├── EnvelopeCodec.java
│   └── dto/
├── policy/
│   └── AccessPolicyService.java
├── usage/
│   ├── QuotaService.java
│   └── RedisRateLimiter.java
├── audit/
│   ├── AuditController.java
│   ├── AuditService.java
│   ├── AuditChain.java
│   ├── AuditEventMapper.java
│   └── dto/
└── admin/
    ├── UserAdminController.java
    ├── UserAdminService.java
    └── dto/
```

规则：**package-by-feature**，Controller/Service/Mapper/DTO 属于同一业务包；禁止全局 `controller/`、`service/`、`dto/` 包。跨 feature 只调用对方的 public Service/API，不直接引用对方的 Mapper/Entity。测试目录镜像主代码：`src/test/java/com/keyforge/<feature>/`。

依赖方向：`feature controller → feature service → policy/usage/keymgmt/crypto/audit → common`；`config` 只提供基础设施 Bean；不允许业务包反向依赖 Controller。需要强制时用 ArchUnit，不靠口头约定。

### 10.2.1 资源与测试目录

```text
src/main/resources/
├── application.yml                 # 非敏感默认值
├── application-dev.yml
├── application-prod.yml
├── application-test.yml
├── db/migration/keyforge/          # 业务库 Flyway
├── db/migration/audit/             # 审计库 Flyway（独立 history）
├── mapper/keymgmt/                 # 仅复杂 SQL 使用 XML
├── mapper/audit/
├── redis/                          # Lua 脚本
└── logback-spring.xml

src/test/java/com/keyforge/<feature>/   # 镜像主代码包
src/test/resources/                     # Testcontainers 初始化、固定向量
```

简单 CRUD 用 `BaseMapper`，不写 XML；只有配额原子更新、行锁、批量审计等需要明确 SQL 的场景才建 Mapper XML。

### 10.2.2 仓库目录

```text
keyforge/
├── backend/                 # Spring Boot 应用（Java 包结构见 10.2）
├── frontend/                # React 19 + AntD 6
│   └── src/{pages,components,api,lib,styles}
├── tests/api/               # 黑盒验收（Node 内置 test runner）
├── perf/k6/                 # k6 场景
├── docs/                    # 01–10 编号文档
├── design/                  # tokens.json 等设计令牌
├── prototype/               # HTML 原型与截图（行为/视觉参考）
├── scripts/                 # 构建、测试、性能、密钥初始化
├── testdata/                # 测试原始数据（CSV/JSON/日志）
└── README.md
```

规则：文档按编号排序；测试文件带 FT/ST 编号；`testdata/` 保留可复核原始数据；`secrets/`、`data/`、`pgdata/`、`redisdata/`、`target/`、`node_modules/` 不入库。

## 10.3 分层规则

| 层 | 允许 | 禁止 |
| --- | --- | --- |
| Controller | 参数校验、调用应用服务、组装响应、状态码 | 业务判断、事务、Mapper、密码运算 |
| Application Service | 用例编排、事务边界、权限/配额调用、审计挂钩 | HTTP 类型、直接返回 Entity |
| Domain | 状态机、值对象、不变量、纯计算 | Spring 注解、数据库访问 |
| Mapper | SQL/CRUD、行锁、原子更新、批量 | 业务规则、审计判定、返回 Entity |
| Crypto/Audit | 原语、信封、链、组提交 | 依赖 Controller、返回 Entity |

Controller 只依赖 Service；Service 不注入 `HttpServletRequest`；审计的 `requestId` 由过滤器写入 `RequestContext`/MDC，Service 读取抽象值。

## 10.4 命名

- 类：`PascalCase`；接口不加 `I` 前缀；实现类必要时 `DefaultXxx`。
- 方法：动词开头（`createKey`、`resolveForUse`、`verifyChain`）。
- 布尔：`is/has/can`；避免 `flag`、`data`、`info` 等空泛名。
- 包：全小写；数据库表/列：`snake_case`；JSON/Java：`camelCase`。
- 错误码：`KF-xxxx`，枚举 `ErrorCode`；不得在代码里散落字符串（除测试断言）。
- 测试：`<Unit>Test` 单元、`<Feature>IT` 集成；测试名带 FT/ST 编号。
- 常量：`UPPER_SNAKE`；时间单位写进名字（`timeoutMs`、`windowSeconds`）。

## 10.5 Controller 与 DTO

- `@RestController` + `@RequestMapping("/api/v1")`；方法路径与 `docs/02` 一致。
- 请求/响应一律 `record`；禁止 Entity 进出 Controller。
- 请求体 `@Valid`；`@NotBlank/@Size/@Pattern`；业务校验在 Service。
- 创建成功用 201；无内容用 204；其余按 `docs/02` 状态码契约。
- 分页参数 `page/size` 有上限；排序字段白名单，禁止把客户端字段拼进 `ORDER BY`。
- 不在 Controller 捕获异常；统一由 `@RestControllerAdvice` 处理。
- 不返回堆栈、SQL、路径、密钥、内部类名。

示例：

```java
@RestController
@RequestMapping("/api/v1/keys")
class KeyController {
    private final KeyLifecycleService lifecycle;

    KeyController(KeyLifecycleService lifecycle) { this.lifecycle = lifecycle; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    KeyResponse create(@Valid @RequestBody CreateKeyRequest request) {
        return KeyResponse.from(lifecycle.create(request.toCommand()));
    }
}
```

## 10.6 Service 与事务

- `@Transactional` 只放在应用服务 public 方法；只读用 `@Transactional(readOnly = true)`。
- 禁止在 Controller、Mapper、私有方法、同类自调用上依赖事务代理。
- 生命周期（create/rotate/activate/revoke/destroy/ACL）一个事务完成业务状态变更；审计 INTENT/RESULT 由 `ControlPlaneExecutor` 在事务外编排。
- 禁止在事务中执行 SM2 签名、大 payload 加解密、Redis 网络调用；先解析/配额，提交后做 CPU 工作，再写审计。
- 配额用 Mapper XML 条件 UPDATE，不能先查后写；生命周期用 `SELECT ... FOR UPDATE`；不使用 JPA `@Lock`。
- 缓存失效在事务提交后执行（`TransactionSynchronization`）；不要在事务内 DEL 后回滚导致缓存脏。
- 不跨两个数据源做 XA；业务库/审计库的收敛策略见 `docs/02` 2.7.3。

## 10.7 持久化（MyBatis-Plus）

- 业务库使用 **MyBatis-Plus 3.5.19**（`mybatis-plus-spring-boot4-starter`）；不引入 JPA/Hibernate。
- 实体：`@TableName`、`@TableId`、`@Version`（`row_version`）、`@TableField`；表/列名显式，不依赖驼峰猜测。
- 简单 CRUD 用 `BaseMapper`；**不使用 `IService`/`ServiceImpl`**，Service 直接注入 Mapper，保持领域服务显式。
- 配额扣减、生命周期行锁、批量审计用 Mapper XML/注解写明确 SQL：
  - 配额：一条条件 `UPDATE ... WHERE used < limit`，返回 0 行区分“配额耗尽/密钥不存在”。
  - 生命周期：`SELECT ... FOR UPDATE`，在事务内串行化轮换/吊销。
  - 审计：独立 DataSource + 独立 `SqlSessionFactory`，`AuditEventMapper` 批量 INSERT/SELECT。
- 分页使用 `PaginationInnerInterceptor`，`maxLimit=200`；禁止无界查询。
- 配置 `MybatisPlusInterceptor`：`PaginationInnerInterceptor(maxLimit=200)` + `OptimisticLockerInnerInterceptor`；不使用逻辑删除，生命周期状态显式管理。
- Wrapper 只用于条件拼装；禁止 `${}`、禁止把客户端字段直接拼进 `ORDER BY`；排序字段白名单。
- 多表读取禁止循环单查（N+1）：版本/ACL 用 `IN`/`selectBatchIds` 一次取回。
- 二进制密钥材料映射 `byte[]` + `JdbcType=BINARY`/PostgreSQL `BYTEA`；`wrapped_material` 不得映射为 `String`。
- 审计库与业务库的 `SqlSessionFactory`/`MapperScan` 分开配置，不跨库事务；控制面收敛仍按 `docs/02` 2.7.3。
- MyBatis 日志级别 `INFO`，禁止 `StdOutImpl`；不打印含密钥/明文/token 的 SQL 参数。
- Flyway 管 schema；不引入 `ddl-auto` 或运行时建表。
- Flyway 迁移只前进；不修改已提交的 `V*` 文件；索引/约束随迁移提交。
- 时间统一 `Instant`/`OffsetDateTime` UTC；数据库 `timestamptz`。

## 10.8 密码与密钥

- 只通过 `CryptoEngine`/`EnvelopeCodec` 调用 BC；Service 不直接 `Cipher.getInstance`。
- 密钥解包后必须在 `finally` 中 `Arrays.fill(secret, (byte) 0)`；异常路径同样清零。
- 信封先校验长度/字段再分配；`ctLen` 上限 1 MiB；禁止 `new String(plaintext)`。
- 随机数只来自 `RandomSource`（JCA `SecureRandom`）；禁止 `Math.random`、`Random`、时间戳、UUID 当密钥。
- 禁止在 DTO、日志、异常消息、审计 detail 中出现密钥、明文、token、完整信封。
- 新增算法/模式必须先改 `docs/02` 与测试；不得在实现中“顺手”扩展。

## 10.9 Sa-Token 与授权

- 登录：校验 Argon2id（BC）→ 记录失败次数 → `StpUtil.login(userId)` → 返回 token。
- 端点权限：`@SaCheckRole("ADMIN")` 等注解；资源级 ACL 在 `AccessPolicyService`，不能只靠注解。
- `StpInterface` 从 PostgreSQL 读取角色/权限，缓存 60 s；角色变更/锁定/改密后 `StpUtil.kickout(userId)` 并删缓存。
- 禁止在 Controller 里 `StpUtil.hasRole` 后直接放行；禁止把角色写进 token/前端存储。
- 未授权资源统一 404；端点级角色拒绝 403；不要在错误消息里区分“存在但无权”。
- 密码修改、角色修改、锁定必须在同一用例内踢出会话并写审计。

## 10.10 异常与错误响应

- 业务异常抛 `ApiException(ErrorCode, detail)`；不要抛 `RuntimeException("...")` 让上层猜状态码。
- `ErrorCode` 枚举包含 `code/httpStatus/defaultDetail`；与 `docs/02` 2.6.7 一一对应。
- `@RestControllerAdvice` 处理：`ApiException`、参数校验、Sa-Token 未登录/无角色、`Exception` 兜底。
- 响应 `application/problem+json`，字段 `type/title/status/code/detail/requestId`。
- 兜底日志记录异常与 requestId，响应只给通用文案；不泄漏类名/堆栈/SQL。
- 禁止 `e.printStackTrace()`、`System.out.println`。

## 10.11 日志与审计

- SLF4J 参数化日志；结构化字段：`requestId`、`userId`、`action`、`outcome`、`keyId`、`durationMs`。
- 不记录：password、token、Authorization、密钥材料、明文、完整信封、MK。
- 审计只经 `AuditService`：控制面 INTENT/RESULT；数据面组提交；审计失败按失败关闭返回 503。
- 审计 detail 用白名单字段，≤ 2 KiB；`canonicalJson` 唯一实现，禁止各处自定义哈希输入。
- 不把审计日志写到业务库或普通日志文件冒充审计。

## 10.12 配置

- 用 `@ConfigurationProperties(prefix = "keyforge")` 的 `record`，加 `@Validated`；禁止散落 `@Value`。
- 配置项与 `docs/02` 2.10 对齐；新增配置必须同时更新文档与 `env.txt` 样例。
- `application.yml` 只放非敏感默认值；数据库/Redis 口令、MK 路径用环境变量/Compose secret。
- `dev/test/prod` profile 明确；`prod` 禁止审计关闭、调试端点、Swagger 公网开放。
- 时间、限流、配额、批量大小都可配置；不得在代码里写魔法数。

## 10.13 Redis 使用

- 键前缀：`satoken:*`、`kf:key:*`、`kf:rl:*`、`kf:login:*`；新增键必须登记到 `docs/02` 2.7.4。
- Lua 脚本放 `src/main/resources/redis/`，用 `DefaultRedisScript` 加载；禁止在 Java 字符串里拼脚本。
- 缓存值为非敏感元数据；TTL 必须有；写后失效；不得缓存明文/密钥/token 以外的秘密。
- Redis 不可用：认证/限流失败关闭 503（`KF-4002`），不降级为无认证/无限流。
- 不用 Redis 做配额权威（PostgreSQL 条件更新才是权威）。

## 10.14 测试

- JUnit Jupiter 6.1.3；单元测试不启动 Spring；`@SpringBootTest` 仅用于需要双数据源/Redis/审计的集成测试。
- 集成测试用 Testcontainers 2.0.5；双库初始化脚本入库；不依赖本机预装 PG/Redis。
- Controller 用 MockMvc；Sa-Token 登录在测试 helper 中完成，不用伪造 session。
- 测试数据唯一（`UUID` 后缀）；不共享可变状态；不依赖执行顺序；不使用 `Thread.sleep`。
- 时间相关用注入 `Clock`；随机相关用固定种子/可替换 `RandomSource`。
- 测试名带 FT/ST 编号；一个测试一个行为；断言状态码 + `code` + 关键字段。
- 新增行为先写失败测试；修复缺陷先复现；性能脚本改动重跑基线。
- 禁止 `@Disabled` 长期存在；CI/本地必须能解释每个跳过。

## 10.15 代码风格

- 4 空格缩进、120 列、LF、UTF-8；见根目录 `.editorconfig`。
- 构造器注入；字段 `final`；不使用 Lombok（DTO 用 `record`，MyBatis 实体显式 getter/setter）。
- 不在接口返回 `null`；用 `Optional` 仅作返回值；入参用 `Objects.requireNonNull`。
- 优先 `record`、`sealed`、`switch` 表达式；避免可变静态状态。
- 异常只用于异常路径；不用异常做流程控制。
- 单个方法尽量 ≤ 40 行；嵌套 ≤ 3 层；提前 return。
- 显式 import；禁止 `import *`；删除未使用代码与注释掉的代码。
- `Instant.now(clock)`；禁止 `System.currentTimeMillis()` 散落业务代码。

## 10.16 禁止清单

- Spring Security / JWT / 自建 token 会话。
- H2 / `ddl-auto=update` / 运行时 DDL / JPA/Hibernate。
- 自研或修改国密算法、S 盒、轮函数、曲线参数。
- 明文密钥、`String` 存密钥、日志打印 payload/token。
- Controller 开事务、Mapper 出现在 Controller、Entity 直接返回。
- `@Transactional` 私有方法/自调用；事务内做 SM2/大 payload/Redis 调用。
- 硬编码口令/密钥/连接串；把 secret 提交到 Git。
- `System.out`、`printStackTrace`、吞异常。
- 前端隐藏按钮当作授权；服务端必须判定。
- 用 Redis 替代 PostgreSQL 做配额权威。

## 10.17 评审清单

- [ ] 路径/状态码/错误码与 `docs/02` 一致。
- [ ] Controller 无业务逻辑、无事务、无 Entity。
- [ ] Service 事务边界正确；密码运算不在事务内。
- [ ] 资源 ACL 与角色注解同时存在；未授权 404/403 语义正确。
- [ ] 密钥/明文/token 不出现在日志、DTO、异常、审计 detail。
- [ ] 配额是原子 UPDATE；缓存失效在提交后。
- [ ] 审计只经 `AuditService`；失败关闭。
- [ ] Flyway 迁移可前进；无 JPA/`ddl-auto`/运行时 DDL；Mapper XML 可读。
- [ ] 单元/集成测试命名与断言符合 `docs/07`；无 sleep/顺序依赖。
- [ ] 新增配置已进 `docs/02` 与样例；无硬编码秘密。
- [ ] 代码通过格式化/静态检查；无未使用代码。

## 10.18 Definition of Done

一个后端改动完成需同时满足：

1. 失败的测试已先写并转绿；
2. `mvn verify` 通过（单元 + Testcontainers 集成）；
3. API/格式/错误码文档同步；
4. 审计、权限、失败关闭路径已覆盖；
5. 无秘密、无明文密钥、无 `System.out`；
6. 性能敏感路径有基线数据或明确说明不涉及。
