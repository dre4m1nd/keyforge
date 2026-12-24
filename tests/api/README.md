# KeyForge API 测试说明

## Smoke（`smoke.test.js`）

使用 Node 内置 test runner + 真实 HTTP + 真实 PostgreSQL。默认需已有可登录 admin（通过 `KEYFORGE_ADMIN_PASSWORD` 提供当前口令；若首次启动被要求改密，设置 `KEYFORGE_ADMIN_NEW_PASSWORD`）。

```bash
export KEYFORGE_BASE_URL=http://127.0.0.1:8080
export KEYFORGE_ADMIN_PASSWORD='...'
# optional
export KEYFORGE_ADMIN_NEW_PASSWORD='...'
export KEYFORGE_AUDITOR_PASSWORD='Auditor!Dev2026'
scripts/test-api.sh
```

当前 smoke 覆盖：

- 自助注册 USER、重复注册 `KF-1005`；
- admin 登录与强制改密处理、auditor 登录；
- 密钥创建（SM4-GCM / SM2）、归属与默认额度；
- 加密/解密回环（含 AAD）、轮换后旧信封可解、回滚、当前版本加密；
- SM2 签名/验签；
- 封禁/解封：旧会话 401、密钥运算冻结 `KF-2010`、解封恢复；
- 管理员代操作加密（`adminOverride=true`、L3 审计）；
- 审计查询、USER 可见性（actorId 或 ownerId）、越权单条 404；
- AUDITOR 写接口 403 `KF-2001`；
- 密钥配额耗尽 429 `KF-2007`、限流 429 `KF-2008` + `Retry-After`；
- 算法停用/启用（SM4-GCM）与 `KF-2009`、停用期间管理动作仍可执行；
- 管理员创建 AUDITOR（首次登录 `KF-1003`）、改密后登录、用户额度、禁止封禁 ADMIN；
- 销毁确认与销毁后 `KF-2003`；AUDITOR 创建密钥 403。

**安全测试（`security.test.js`）**：覆盖令牌伪造/注销、角色越权、跨用户隔离、连续 10 次错误口令锁定、信封篡改/AAD 错配/截断、载荷上限与畸形 JSON、SM2 公钥导出与错误签名、应用/凭证/授权端到端（未授权 404、缺权限 403、吊销/暂停后 401、最多 2 个活跃凭证）以及跨用户应用/凭证访问。

```bash
cd tests/api
KEYFORGE_ADMIN_PASSWORD='...' KEYFORGE_BASE_URL=http://127.0.0.1:8080 \
  node --test --test-concurrency=1 security.test.js
```

原始测试输出归档在 `testdata/`（见 `testdata/README.md`）。

## 并发脚本（`concurrency.js`）

```bash
export KEYFORGE_BASE_URL=http://127.0.0.1:8080
export KEYFORGE_ADMIN_PASSWORD='...'   # 可选；用于管理员设置额度，否则由用户自行设额度
node tests/api/concurrency.js
```

输出 JSON 报告：`KEYFORGE_LEVELS`（默认 `1,8,32,64`）各并发级别下的总请求数、耗时、吞吐、p50/p95/p99 与状态分布，并执行“密钥额度 10、100 并发”的超卖检查。默认限流容量 20、每秒补 5；若要让配额检查不受限流干扰，用以下配置启动后端：

```bash
KEYFORGE_RATE_LIMIT_CAPACITY=100000 KEYFORGE_RATE_LIMIT_REFILL=100000 \
  java -jar backend/target/keyforge-1.0.0-SNAPSHOT.jar
```

可用 `KEYFORGE_LEVELS`、`KEYFORGE_PER_WORKER` 调整负载。测试会创建随机 `perf-*` 用户/密钥并在结束时销毁可销毁密钥；审计不删除。

## 其他说明

- 语法检查：`scripts/check-tests.sh`（对 `tests/api/*.js` 执行 `node --check`）。
- 当前仓库不包含 Testcontainers、Playwright、k6 脚本或 `testdata/` 原始数据目录。
