# KeyForge 前端原型

静态可点击原型，用于在编码前确认页面流、字段、角色边界与状态。**不连接后端，不产生真实密钥**。

## 打开

```bash
cd prototype
python3 -m http.server 4173
# 浏览器打开 http://127.0.0.1:4173
```

或直接打开 `prototype/index.html`（无构建、无外部依赖）。

## 演示账号

登录页三张卡片即三种角色；进入后右上角可随时切换：

| 角色 | 可见页面 | 关键约束 |
| --- | --- | --- |
| ADMIN | 概览、密钥、用户 | 可创建/轮换/激活/吊销/销毁；无密码运算入口；不可读审计 |
| USER | 概览、密钥（只读）、运算台 | 仅被 ACL 授权的密钥；可加解密/签名验签 |
| AUDITOR | 概览、密钥（只读）、审计 | 只读元数据与审计；可执行链校验 |

## 已实现的原型交互

- 创建 SM4/SM2 密钥（内存数据，自动授予 `app-archive`）。
- 轮换版本、激活旧版本、吊销、输入名称确认销毁。
- 加密生成假 `KFEN` 信封；解密校验前缀；签名/验签模拟。
- 审计查询筛选、链校验结果、检查点。
- 用户创建、角色切换、退出。
- 角色切换会实时裁剪菜单、按钮与页面访问。

## 边界

- 所有数据、哈希、签名、信封均为假数据。
- 不包含真实登录、Sa-Token、SM2/SM3/SM4 运算、配额/限流、数据库。
- 页面字段与 API 契约以 `docs/02` 为准；原型只用于评审，不作为交付系统。

评审要点见 `docs/08-前端原型说明.md`。

## 深链（便于评审/截图）

```text
?role=ADMIN&view=keys
?role=ADMIN&view=key-detail
?role=USER&view=crypto
?role=AUDITOR&view=audit
```

## 截图

`screenshot-login.png`、`screenshot-dashboard.png`、`screenshot-keys.png`、`screenshot-key-detail.png`、`screenshot-crypto.png`、`screenshot-audit.png` 均由 Chrome headless 实际渲染。
