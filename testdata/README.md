# KeyForge 测试原始数据（testdata/）

> 采集日期：2026-12-24 · 环境：WSL2 / 16 vCPU AMD Ryzen 7 6800H / 7.4 GiB / JDK 21.0.13.1 / Node 26.14.0 / PostgreSQL 18.7 / Spring Boot 4.2.0
> 所有账号、密钥与明文均为合成数据，不含真实个人信息；测试数据库为独立库 `keyforge_eval`。

## 1. 文件清单与报告对应关系

| 路径 | 内容 | 报告位置 |
| --- | --- | --- |
| `env.txt` | 测试环境、版本与限流配置 | 5.1 |
| `functional/backend-unit-tests.log` | `./mvnw test` 完整输出（10 tests, 0 failures） | 表 5-1、5.2 |
| `functional/surefire-reports/*.xml` | Surefire 原始 XML（3 个测试类） | 表 5-1 |
| `functional/frontend-tests.log`、`frontend-vitest.json` | Vitest 4 文件 9 测试日志与 JSON | 表 5-1、5.2 |
| `functional/frontend-check.log` | Biome 静态检查（46 files，无修复） | 表 5-1 |
| `functional/frontend-build.log` | Vite 生产构建（成功） | 表 5-1 |
| `functional/api-smoke.log` | `tests/api/smoke.test.js` 输出（1 passed） | 表 5-1、5.2 |
| `security/security-checks.log` | `tests/api/security.test.js` 10 组安全检查输出 | 表 5-4 |
| `performance/concurrency-run{1,2,3}.log` | 3 轮并发脚本原始 stdout（JSON + 表格） | 5.3 |
| `performance/concurrency-run{1,2,3}.json` | 从原始 stdout 提取的 JSON | 5.3、表 5-3 |
| `performance/concurrency-summary.csv` | 3 轮 × 4 并发级别的吞吐/分位汇总 | 表 5-3、图 5-1 |
| `performance/quota-oversell.csv` | 3 轮额度 10 / 100 并发超卖检查 | 5.3 |
| `performance/performance-chart.png` | 图 5-1 源图（3 轮中位数） | 图 5-1 |
| `logs/backend-smoke.log`、`backend-perf.log` | 后端启动与运行日志（功能/性能两套配置） | 复现留证 |

## 2. 复现步骤

```bash
# 1) 启动 PostgreSQL 18.7
docker compose up -d

# 2) 构建后端（JDK 21）
export JAVA_HOME=$HOME/.sdkman/candidates/java/21.0.13.1+2-tem
export PATH=$JAVA_HOME/bin:$PATH
cd backend && ./mvnw test && ./mvnw package -DskipTests && cd ..

# 3) 启动后端（功能/安全测试使用默认限流：容量 20、每秒补 5）
KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD='Admin!Bootstrap9' \
SPRING_DATASOURCE_PASSWORD=keyforge_app_dev \
KEYFORGE_MIGRATION_PASSWORD=keyforge_migrator_dev \
java -jar backend/target/keyforge-1.0.0-SNAPSHOT.jar

# 4) 功能与安全测试
cd frontend && npm test && npm run check && npm run build && cd ..
KEYFORGE_ADMIN_PASSWORD='Admin!Bootstrap9' scripts/test-api.sh
cd tests/api && KEYFORGE_ADMIN_PASSWORD='Admin!Bootstrap9' \
  node --test --test-concurrency=1 security.test.js

# 5) 性能测试：以高限流重启后端后执行
KEYFORGE_RATE_LIMIT_CAPACITY=100000 KEYFORGE_RATE_LIMIT_REFILL=100000 \
  java -jar backend/target/keyforge-1.0.0-SNAPSHOT.jar
KEYFORGE_ADMIN_PASSWORD='Admin!Bootstrap9' node tests/api/concurrency.js
```

说明：

- 本次测试使用独立数据库 `keyforge_eval`（`SPRING_DATASOURCE_URL` / `KEYFORGE_MIGRATION_URL` 指向它），避免污染开发库 `keyforge`；`keyforge_migrator` 执行 Flyway V1–V6，`keyforge_app` 运行服务。
- `security.test.js` 与 `smoke.test.js` 每次运行使用随机后缀创建合成账号/密钥；登录锁定用例会留下一个锁定 15 分钟的合成账号，属预期行为。
- 性能第 1 轮包含 JVM 冷启动，吞吐低于第 2、3 轮；报告取 3 轮中位数并注明范围。
- 本目录是原始证据归档，不覆盖失败记录；若复测失败，应新增文件并说明，不修改既有数据。
