# KeyForge API tests

## Smoke（v0.4 模型）

覆盖：注册与重复注册、三角色登录、算法白名单、用户自建密钥、SM4 加解密、
轮换后旧信封仍可解、版本回溯、SM2 签名验签、封禁踢会话并冻结密钥、解封恢复、
管理员代操作（L3 审计）、用户日志范围、审计员越权拒绝、密钥配额耗尽、
限流 429 + `Retry-After`、算法关闭全停用、管理员不能封禁管理员、
管理员创建审计员并强制首次改密。

```bash
export KEYFORGE_BASE_URL=http://127.0.0.1:8080
export KEYFORGE_ADMIN_PASSWORD='...'
# optional
export KEYFORGE_ADMIN_NEW_PASSWORD='...'
export KEYFORGE_AUDITOR_PASSWORD='Auditor!Dev2026'
scripts/test-api.sh
```

测试会注册随机用户、创建随机命名的密钥，并在结束时销毁能销毁的密钥。

## 并发脚本

```bash
KEYFORGE_ADMIN_PASSWORD='...' node tests/api/concurrency.js
```

输出 JSON 报告：1/8/32/64 并发下的吞吐、p50/p95/p99 与状态分布，外加
“密钥配额 10 次、100 并发”超额检查。默认限流容量 20/秒补 5；若要让配额检查
不受限流干扰，用以下配置启动后端：

```bash
KEYFORGE_RATE_LIMIT_CAPACITY=100000 KEYFORGE_RATE_LIMIT_REFILL=100000 \
  java -jar backend/target/keyforge-1.0.0-SNAPSHOT.jar
```

可用 `KEYFORGE_LEVELS=1,8,32,64`、`KEYFORGE_PER_WORKER=15` 调整负载。
