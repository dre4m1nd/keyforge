const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

const roleNames = { ADMIN: 'admin', USER: 'app-archive', AUDITOR: 'auditor-lin' };
const roleNotes = {
  ADMIN: '管理员视图：可创建/轮换/激活/吊销/销毁密钥与用户；按职责分离，不显示密码运算入口，也不可读取审计明细。',
  USER: '应用使用者视图：只显示被 ACL 授权的密钥；可进入运算台执行加解密/签名验签；看不到密钥管理与用户管理操作。',
  AUDITOR: '审计员视图：只读密钥元数据与审计日志；可执行链式校验；不显示密码运算与密钥写操作。',
};
const roleViews = {
  ADMIN: ['dashboard', 'keys', 'key-detail', 'users'],
  USER: ['dashboard', 'keys', 'key-detail', 'crypto'],
  AUDITOR: ['dashboard', 'keys', 'key-detail', 'audit'],
};
const viewTitles = {
  dashboard: '概览',
  keys: '密钥管理',
  'key-detail': '密钥详情',
  crypto: '密码运算',
  audit: '审计日志',
  users: '用户管理',
};

const now = () => new Date().toISOString().slice(0, 19).replace('T', ' ');
const hex = (length = 12) => Array.from(window.crypto.getRandomValues(new Uint8Array(Math.ceil(length / 2))), (b) => b.toString(16).padStart(2, '0')).join('').slice(0, length);
const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (char) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[char]));

const db = {
  keys: [
    {
      id: 'kf-3b2a1c9e',
      name: 'archive-dek',
      type: 'SYMMETRIC',
      alg: 'SM4-GCM-128',
      state: 'ACTIVE',
      activeVersion: 3,
      owner: 'ADMIN',
      createdAt: '2026-11-12 10:20',
      purposes: ['ENCRYPT', 'DECRYPT'],
      quota: { total: 10000000, window: 1000000, used: 1823400, windowUsed: 18234, windowSeconds: 3600 },
      acl: [
        { principal: 'app-archive', perms: 'ENCRYPT, DECRYPT' },
        { principal: 'svc-report', perms: 'ENCRYPT' },
      ],
      versions: [
        { v: 3, state: 'ACTIVE', at: '2026-12-01 09:12' },
        { v: 2, state: 'DEPRECATED', at: '2026-11-20 14:30' },
        { v: 1, state: 'DEPRECATED', at: '2026-11-12 10:20' },
      ],
    },
    {
      id: 'kf-8c7d55a1',
      name: 'sign-doc',
      type: 'ASYMMETRIC',
      alg: 'SM2',
      state: 'ACTIVE',
      activeVersion: 1,
      owner: 'ADMIN',
      createdAt: '2026-11-15 16:02',
      purposes: ['SIGN', 'VERIFY'],
      quota: { total: 500000, window: 100000, used: 23410, windowUsed: 412, windowSeconds: 3600 },
      acl: [
        { principal: 'app-archive', perms: 'SIGN, VERIFY' },
        { principal: 'doc-signer', perms: 'SIGN' },
      ],
      versions: [{ v: 1, state: 'ACTIVE', at: '2026-11-15 16:02' }],
    },
    {
      id: 'kf-1f0e9d42',
      name: 'report-dek',
      type: 'SYMMETRIC',
      alg: 'SM4-GCM-128',
      state: 'ACTIVE',
      activeVersion: 1,
      owner: 'ADMIN',
      createdAt: '2026-12-02 08:40',
      purposes: ['ENCRYPT', 'DECRYPT'],
      quota: { total: 2000000, window: 200000, used: 90120, windowUsed: 88420, windowSeconds: 3600 },
      acl: [{ principal: 'app-archive', perms: 'ENCRYPT, DECRYPT' }],
      versions: [{ v: 1, state: 'ACTIVE', at: '2026-12-02 08:40' }],
    },
    {
      id: 'kf-5a6b7c8d',
      name: 'legacy-dek',
      type: 'SYMMETRIC',
      alg: 'SM4-GCM-128',
      state: 'REVOKED',
      activeVersion: 2,
      owner: 'ADMIN',
      createdAt: '2026-09-18 11:11',
      purposes: ['ENCRYPT', 'DECRYPT'],
      quota: { total: 100000, window: 10000, used: 99999, windowUsed: 0, windowSeconds: 3600 },
      acl: [],
      versions: [
        { v: 2, state: 'RETIRED', at: '2026-10-01 12:00' },
        { v: 1, state: 'RETIRED', at: '2026-09-18 11:11' },
      ],
    },
    {
      id: 'kf-7e6f5a4b',
      name: 'audit-seal',
      type: 'ASYMMETRIC',
      alg: 'SM2',
      state: 'ACTIVE',
      activeVersion: 1,
      owner: 'ADMIN',
      createdAt: '2026-10-20 09:00',
      purposes: ['SIGN', 'VERIFY'],
      quota: { total: 100000, window: 20000, used: 1502, windowUsed: 190, windowSeconds: 3600 },
      acl: [],
      versions: [{ v: 1, state: 'ACTIVE', at: '2026-10-20 09:00' }],
    },
  ],
  users: [
    { username: 'admin', role: 'ADMIN', state: 'ACTIVE', last: '2026-12-09 09:40' },
    { username: 'app-archive', role: 'USER', state: 'ACTIVE', last: '2026-12-09 09:41' },
    { username: 'doc-signer', role: 'USER', state: 'ACTIVE', last: '2026-12-08 16:22' },
    { username: 'auditor-lin', role: 'AUDITOR', state: 'ACTIVE', last: '2026-12-09 09:45' },
  ],
  audit: [
    { seq: 18432, ts: '2026-12-09 09:45:10', action: 'AUDIT_VERIFY', actor: 'auditor-lin', role: 'AUDITOR', resource: 'audit-log', outcome: 'SUCCESS', code: '', hash: 'c41d7e9a0b2f' },
    { seq: 18431, ts: '2026-12-09 09:41:22', action: 'CRYPTO_ENCRYPT', actor: 'app-archive', role: 'USER', resource: 'archive-dek', outcome: 'SUCCESS', code: '', hash: '9f3a6c22e1b2' },
    { seq: 18430, ts: '2026-12-09 09:40:58', action: 'KEY_ROTATE', actor: 'admin', role: 'ADMIN', resource: 'archive-dek', outcome: 'SUCCESS', code: '', hash: '7b2e1d4c8a90' },
    { seq: 18429, ts: '2026-12-09 09:40:44', action: 'CRYPTO_DECRYPT', actor: 'app-archive', role: 'USER', resource: 'archive-dek', outcome: 'SUCCESS', code: '', hash: '2f6c8b0a1d3e' },
    { seq: 18428, ts: '2026-12-09 09:39:12', action: 'KEY_CREATE', actor: 'admin', role: 'ADMIN', resource: 'report-dek', outcome: 'SUCCESS', code: '', hash: '55a1c9e0b7d4' },
    { seq: 18427, ts: '2026-12-09 09:38:40', action: 'CRYPTO_SIGN', actor: 'doc-signer', role: 'USER', resource: 'sign-doc', outcome: 'SUCCESS', code: '', hash: 'e8b4a2d6c0f1' },
    { seq: 18426, ts: '2026-12-09 09:37:05', action: 'CRYPTO_ENCRYPT', actor: 'app-archive', role: 'USER', resource: 'legacy-dek', outcome: 'DENIED', code: 'KF-2003', hash: 'a7d3f1b8c2e6' },
    { seq: 18425, ts: '2026-12-09 09:35:18', action: 'KEY_REVOKE', actor: 'admin', role: 'ADMIN', resource: 'legacy-dek', outcome: 'SUCCESS', code: '', hash: '3c9e7a1d5b8f' },
  ],
};

const state = {
  role: null,
  view: 'dashboard',
  selectedKeyId: null,
  tab: 'encrypt',
  keySearch: '',
  keyState: 'ALL',
  auditAction: 'ALL',
  auditSearch: '',
};

function visibleKeys() {
  if (state.role === 'ADMIN' || state.role === 'AUDITOR') return db.keys;
  const user = roleNames[state.role];
  return db.keys.filter((key) => key.acl.some((entry) => entry.principal === user));
}

function selectedKey() {
  const keys = visibleKeys();
  return keys.find((key) => key.id === state.selectedKeyId) || keys[0] || null;
}

function stateBadge(value) {
  const map = { ACTIVE: 'success', REVOKED: 'danger', DESTROYED: 'neutral', DEPRECATED: 'warn', RETIRED: 'neutral', SUCCESS: 'success', DENIED: 'warn', FAILED: 'danger' };
  return `<span class="badge ${map[value] || 'neutral'}">${esc(value)}</span>`;
}

function usageRatio(key) {
  return key.quota.window ? key.quota.windowUsed / key.quota.window : 0;
}

function setRole(role) {
  state.role = role;
  $('#loginScreen').classList.add('hidden');
  $('#shell').classList.remove('hidden');
  $('#roleSelect').value = role;
  $('#currentUser').textContent = roleNames[role];
  if (!roleViews[role].includes(state.view)) state.view = 'dashboard';
  renderAll();
  toast(`已切换为 ${role} 视图`);
}

function showView(view) {
  if (!state.role || !roleViews[state.role].includes(view)) {
    toast('当前角色无权访问该页面', true);
    return;
  }
  state.view = view;
  if (view === 'key-detail' && !selectedKey()) state.view = 'keys';
  renderAll();
  window.scrollTo({ top: 0, behavior: 'smooth' });
}

function applyRoleUI() {
  $$('#sidebarNav [data-view]').forEach((item) => {
    item.classList.toggle('hidden', !roleViews[state.role].includes(item.dataset.view));
  });
  let visibleIndex = 1;
  $$('#sidebarNav [data-view]:not(.hidden)').forEach((item) => {
    const mark = $('.nav-mark', item);
    if (mark) mark.textContent = String(visibleIndex++).padStart(2, '0');
  });
  $$('[data-admin-only]').forEach((element) => element.classList.toggle('hidden', state.role !== 'ADMIN'));
  $$('[data-user-only]').forEach((element) => element.classList.toggle('hidden', state.role !== 'USER'));
  $$('[data-auditor-only]').forEach((element) => element.classList.toggle('hidden', state.role !== 'AUDITOR'));
  $('#roleNote').textContent = roleNotes[state.role] || '';
}

function renderAll() {
  applyRoleUI();
  $('#viewTitle').textContent = viewTitles[state.view] || 'KeyForge';
  $$('.view').forEach((view) => view.classList.toggle('active', view.id === `view-${state.view}`));
  $$('#sidebarNav [data-view]').forEach((item) => item.classList.toggle('active', item.dataset.view === state.view));
  renderDashboard();
  renderKeys();
  renderKeyDetail();
  renderCrypto();
  renderAudit();
  renderUsers();
}

function renderDashboard() {
  const keys = visibleKeys();
  const alerts = keys.filter((key) => usageRatio(key) >= 0.8).length;
  $('#statKeys').textContent = String(keys.length);
  $('#statActive').textContent = String(keys.filter((key) => key.state === 'ACTIVE').length);
  $('#statAudit').textContent = String(db.audit.length + 18424);
  $('#statAlerts').textContent = String(alerts);
  $('#dashAuditBody').innerHTML = db.audit.slice(0, 5).map((event) => `
    <tr>
      <td class="mono">#${event.seq}</td>
      <td>${esc(event.action)}</td>
      <td>${esc(event.actor)}</td>
      <td>${stateBadge(event.outcome)}</td>
    </tr>`).join('');
  const last = db.audit.reduce((max, event) => Math.max(max, event.seq), 0);
  $('#chainSeq').textContent = `#${last}`;
  $('#chainHash').textContent = db.audit[0] ? db.audit[0].hash : '—';
}

function renderKeys() {
  if (!state.role) return;
  const search = state.keySearch.trim().toLowerCase();
  const keys = visibleKeys().filter((key) => {
    const matchesState = state.keyState === 'ALL' || key.state === state.keyState;
    const haystack = `${key.name} ${key.alg} ${key.id}`.toLowerCase();
    return matchesState && (!search || haystack.includes(search));
  });
  $('#keysCount').textContent = `${keys.length} / ${visibleKeys().length} 把密钥`;
  $('#keysBody').innerHTML = keys.length ? keys.map((key) => {
    const ratio = Math.min(1, usageRatio(key));
    return `<tr>
      <td><div class="name-cell"><strong>${esc(key.name)}</strong><span>${esc(key.id)}</span></div></td>
      <td>${key.type === 'SYMMETRIC' ? '对称' : '非对称'}</td>
      <td class="mono">${esc(key.alg)}</td>
      <td>${stateBadge(key.state)}</td>
      <td>v${key.activeVersion}</td>
      <td>
        <div class="usage-bar ${ratio >= 0.8 ? 'warn' : ''}"><i style="width:${Math.round(ratio * 100)}%"></i></div>
        <span class="muted small">${key.quota.windowUsed.toLocaleString()} / ${key.quota.window.toLocaleString()}</span>
      </td>
      <td><button class="btn tiny" data-key-open="${key.id}">详情</button></td>
    </tr>`;
  }).join('') : '<tr><td colspan="7" class="muted">没有匹配的密钥。</td></tr>';
}

function renderKeyDetail() {
  const container = $('#keyDetail');
  if (!state.role || !container) return;
  const key = selectedKey();
  if (!key) {
    container.innerHTML = '<div class="panel"><p class="muted">当前角色没有可见密钥。</p></div>';
    return;
  }
  state.selectedKeyId = key.id;
  const isAdmin = state.role === 'ADMIN';
  const versionRows = key.versions.map((version) => `
    <tr>
      <td class="mono">v${version.v}</td>
      <td>${stateBadge(version.state)}</td>
      <td class="muted">${esc(version.at)}</td>
      <td>${isAdmin && version.state === 'DEPRECATED' ? `<button class="btn tiny" data-key-action="activate" data-version="${version.v}">激活</button>` : ''}</td>
    </tr>`).join('');
  const aclRows = key.acl.length
    ? key.acl.map((entry) => `<tr><td>${esc(entry.principal)}</td><td class="mono">${esc(entry.perms)}</td></tr>`).join('')
    : '<tr><td colspan="2" class="muted">未授予任何主体</td></tr>';
  const ratio = Math.min(1, usageRatio(key));
  container.innerHTML = `
    <div class="detail-head">
      <div>
        <div class="detail-title"><h1>${esc(key.name)}</h1>${stateBadge(key.state)}</div>
        <p class="detail-sub">${esc(key.id)} · 创建于 ${esc(key.createdAt)} · 所有者 ${esc(key.owner)}</p>
      </div>
      <div class="action-row">
        ${isAdmin && key.state === 'ACTIVE' ? '<button class="btn" data-key-action="rotate">轮换</button>' : ''}
        ${isAdmin && key.state === 'ACTIVE' ? '<button class="btn danger" data-key-action="revoke">吊销</button>' : ''}
        ${isAdmin && key.state === 'REVOKED' ? '<button class="btn danger" data-key-action="destroy">销毁</button>' : ''}
        <button class="btn ghost" data-view-link="keys">返回列表</button>
      </div>
    </div>
    <div class="panel">
      <div class="meta-grid">
        <div class="meta-item"><span>类型 / 算法</span><strong>${key.type} · ${esc(key.alg)}</strong></div>
        <div class="meta-item"><span>用途</span><strong>${esc(key.purposes.join(' / '))}</strong></div>
        <div class="meta-item"><span>主版本</span><strong>v${key.activeVersion}（共 ${key.versions.length} 个版本）</strong></div>
        <div class="meta-item"><span>KEK 包裹</span><strong>KEK v1 · AAD 绑定 keyId/version/type/alg</strong></div>
        <div class="meta-item"><span>总量配额</span><strong>${key.quota.used.toLocaleString()} / ${key.quota.total.toLocaleString()}</strong></div>
        <div class="meta-item"><span>窗口</span><strong>${key.quota.windowUsed.toLocaleString()} / ${key.quota.window.toLocaleString()} 每小时</strong></div>
      </div>
    </div>
    <div class="detail-grid">
      <div class="panel">
        <div class="panel-head"><h3>版本</h3><span class="muted small">DEPRECATED 仅解密/验签</span></div>
        <table class="data-table compact"><thead><tr><th>版本</th><th>状态</th><th>激活时间</th><th></th></tr></thead><tbody>${versionRows}</tbody></table>
      </div>
      <div class="panel">
        <div class="panel-head"><h3>ACL</h3><span class="muted small">最小权限</span></div>
        <table class="data-table compact"><thead><tr><th>主体</th><th>权限</th></tr></thead><tbody>${aclRows}</tbody></table>
        <div style="margin-top:14px">
          <div class="kv"><span>窗口用量</span><strong>${Math.round(ratio * 100)}%</strong></div>
          <div class="usage-bar ${ratio >= 0.8 ? 'warn' : ''}"><i style="width:${Math.round(ratio * 100)}%"></i></div>
          <p class="hint">配额耗尽返回 403 KF-2004；限流返回 429 + Retry-After。原型不执行真实配额扣减。</p>
        </div>
      </div>
    </div>`;
}

const tabConfig = {
  encrypt: { button: '执行加密', label: '明文', placeholder: '输入待加密文本', hint: 'SM4-GCM-128，服务端生成 96-bit nonce 与 128-bit tag；原型生成假信封。' },
  decrypt: { button: '执行解密', label: '信封（KFEN Base64）', placeholder: '粘贴信封，或先在上方加密后复制结果', hint: '解密从信封解析 keyId/版本，AAD 必须与加密时一致；原型只做格式演示。' },
  sign: { button: '执行签名', label: '消息', placeholder: '输入待签名消息', hint: 'SM2 + SM3，DER 签名；原型生成假签名。' },
  verify: { button: '执行验签', label: '签名（Base64）', placeholder: '粘贴签名；包含 bad 则模拟验证失败', hint: '验签失败返回 200 + valid=false，不泄露密钥是否存在；原型用输入内容模拟。' },
};

function cryptoKeys(tab) {
  const asymmetric = tab === 'sign' || tab === 'verify';
  return visibleKeys().filter((key) => key.state === 'ACTIVE' && (asymmetric ? key.type === 'ASYMMETRIC' : key.type === 'SYMMETRIC'));
}

function renderCrypto() {
  if (!state.role) return;
  $$('.tab').forEach((tab) => tab.classList.toggle('active', tab.dataset.tab === state.tab));
  const config = tabConfig[state.tab];
  $('#cryptoTabRun').textContent = config.button;
  $('#cryptoInputLabel').textContent = config.label;
  $('#cryptoInput').placeholder = config.placeholder;
  $('#cryptoHint').textContent = config.hint;
  const select = $('#cryptoKey');
  const keys = cryptoKeys(state.tab);
  const current = select.value;
  select.innerHTML = keys.length
    ? keys.map((key) => `<option value="${key.id}">${esc(key.name)} · v${key.activeVersion} · ${esc(key.alg)}</option>`).join('')
    : '<option value="">无可用密钥</option>';
  if (keys.some((key) => key.id === current)) select.value = current;
  select.disabled = keys.length === 0;
  $('#cryptoTabRun').disabled = keys.length === 0;
  const key = keys.find((item) => item.id === select.value) || keys[0];
  $('#cryptoKeyHint').textContent = key
    ? `${key.alg} · 主版本 v${key.activeVersion} · 用途 ${key.purposes.join('/')}`
    : '当前角色/用途没有可用密钥；请让管理员授权或切换角色。';
}

function runCrypto() {
  const key = db.keys.find((item) => item.id === $('#cryptoKey').value);
  if (!key) {
    toast('没有可用密钥', true);
    return;
  }
  const input = $('#cryptoInput').value;
  const aad = $('#cryptoAad').value;
  let output = '';
  let meta = '';
  if (state.tab === 'encrypt') {
    if (!input) { toast('请输入明文', true); return; }
    const envelope = `KFEN${btoa(String.fromCharCode(...window.crypto.getRandomValues(new Uint8Array(64)))).replace(/=+$/, '')}`;
    output = envelope;
    meta = `<div class="meta-item"><span>keyId / 版本</span><strong>${esc(key.id)} · v${key.activeVersion}</strong></div>
      <div class="meta-item"><span>算法 / 开销</span><strong>${esc(key.alg)} · 59 B header</strong></div>
      <div class="meta-item"><span>明文</span><strong>${input.length} B</strong></div>
      <div class="meta-item"><span>AAD</span><strong>${esc(aad || '（空）')}</strong></div>`;
    addAudit('CRYPTO_ENCRYPT', key);
    toast('加密完成（原型假信封）');
  } else if (state.tab === 'decrypt') {
    if (!input.trim()) { toast('请粘贴信封', true); return; }
    if (!input.trim().startsWith('KFEN')) {
      output = 'KF-3001 ENVELOPE_MALFORMED\n\n原型提示：信封应以 KFEN 开头。';
      meta = '<div class="meta-item"><span>结果</span><strong>拒绝</strong></div><div class="meta-item"><span>错误码</span><strong>KF-3001</strong></div>';
      toast('信封格式错误', true);
      return;
    }
    output = `解密成功（原型模拟）\n\narchive record #2026-1209\n这是业务明文的占位展示，真实实现由服务端返回。\nAAD: ${aad || '（空）'}`;
    meta = `<div class="meta-item"><span>keyId / 版本</span><strong>${esc(key.id)} · v${key.activeVersion}</strong></div>
      <div class="meta-item"><span>结果</span><strong>VALID</strong></div>`;
    addAudit('CRYPTO_DECRYPT', key);
    toast('解密完成（原型模拟）');
  } else if (state.tab === 'sign') {
    if (!input) { toast('请输入消息', true); return; }
    output = `MEUCI${btoa(String.fromCharCode(...window.crypto.getRandomValues(new Uint8Array(56)))).replace(/=+$/, '')}`;
    meta = `<div class="meta-item"><span>算法</span><strong>SM2-SM3 · DER</strong></div>
      <div class="meta-item"><span>keyId / 版本</span><strong>${esc(key.id)} · v${key.activeVersion}</strong></div>
      <div class="meta-item"><span>用户标识</span><strong>1234567812345678</strong></div>
      <div class="meta-item"><span>消息字节</span><strong>${input.length} B</strong></div>`;
    addAudit('CRYPTO_SIGN', key);
    toast('签名完成（原型假签名）');
  } else {
    const signature = input.trim();
    if (!signature) { toast('请输入签名', true); return; }
    const valid = !signature.toLowerCase().includes('bad');
    output = valid ? 'valid = true\n\n签名与消息匹配（原型模拟）。' : 'valid = false\n\n签名与消息不匹配（原型模拟）。';
    meta = `<div class="meta-item"><span>结果</span><strong>${valid ? 'VALID' : 'INVALID'}</strong></div>
      <div class="meta-item"><span>算法</span><strong>SM2-SM3</strong></div>`;
  }
  $('#cryptoOutput').textContent = output;
  $('#cryptoMeta').innerHTML = meta;
}

function renderAudit() {
  if (!state.role) return;
  const search = state.auditSearch.trim().toLowerCase();
  const events = db.audit.filter((event) => {
    const matchesAction = state.auditAction === 'ALL' || event.action === state.auditAction;
    const haystack = `${event.seq} ${event.actor} ${event.resource} ${event.action}`.toLowerCase();
    return matchesAction && (!search || haystack.includes(search));
  });
  $('#auditCount').textContent = `${events.length} 条事件（模拟）`;
  $('#auditBody').innerHTML = events.length ? events.map((event) => `
    <tr>
      <td class="mono">#${event.seq}</td>
      <td class="muted">${esc(event.ts)}</td>
      <td class="mono">${esc(event.action)}</td>
      <td>${esc(event.actor)} <span class="muted small">${esc(event.role)}</span></td>
      <td>${esc(event.resource)}</td>
      <td>${stateBadge(event.outcome)}${event.code ? ` <span class="muted small">${esc(event.code)}</span>` : ''}</td>
      <td class="mono">${esc(event.hash)}</td>
    </tr>`).join('') : '<tr><td colspan="7" class="muted">没有匹配的审计事件。</td></tr>';
}

function verifyAudit() {
  const last = db.audit.reduce((max, event) => Math.max(max, event.seq), 0);
  const box = $('#auditVerifyResult');
  box.classList.remove('hidden', 'bad');
  box.innerHTML = `<strong>链校验通过</strong> · ${db.audit.length} 条（模拟） · 12 ms · 检查点 #${last}<br>
    <span class="small">原型仅展示交互；真实校验会重算 SM3 entryHash 与 HMAC-SM3，并定位 firstInvalidSeq。</span>`;
  toast('审计链校验通过（原型模拟）');
  addAudit('AUDIT_VERIFY', { name: 'audit-log' });
  renderDashboard();
  renderAudit();
  renderKeys();
}

function renderUsers() {
  if (!state.role || state.role !== 'ADMIN') return;
  $('#usersBody').innerHTML = db.users.map((user) => `
    <tr>
      <td><strong>${esc(user.username)}</strong></td>
      <td><span class="badge ${user.role === 'ADMIN' ? 'info' : user.role === 'USER' ? 'success' : 'warn'}">${user.role}</span></td>
      <td>${stateBadge(user.state)}</td>
      <td class="muted">${esc(user.last)}</td>
      <td><button class="btn tiny" data-user-reset="${esc(user.username)}">重置口令</button></td>
    </tr>`).join('');
}

function addAudit(action, key, outcome = 'SUCCESS', code = '') {
  const last = db.audit.reduce((max, event) => Math.max(max, event.seq), 0);
  db.audit.unshift({
    seq: last + 1,
    ts: now(),
    action,
    actor: roleNames[state.role],
    role: state.role,
    resource: key?.name ?? '—',
    outcome,
    code,
    hash: hex(),
  });
}

function openModal({ title, body, confirmText = '确认', danger = false, onConfirm }) {
  $('#modalTitle').textContent = title;
  $('#modalBody').innerHTML = body;
  $('#modalConfirm').textContent = confirmText;
  $('#modalConfirm').className = `btn ${danger ? 'danger' : 'primary'}`;
  $('#modalBackdrop').classList.remove('hidden');
  $('#modalConfirm').onclick = () => {
    if (onConfirm() !== false) closeModal();
  };
}

function closeModal() {
  $('#modalBackdrop').classList.add('hidden');
  $('#modalBody').innerHTML = '';
  $('#modalConfirm').onclick = null;
}

function openCreateKey() {
  if (state.role !== 'ADMIN') return;
  openModal({
    title: '创建密钥',
    confirmText: '创建',
    body: `
      <label>名称<input id="fkName" value="new-dek" maxlength="64"></label>
      <label>类型<select id="fkType"><option value="SYMMETRIC">SYMMETRIC</option><option value="ASYMMETRIC">ASYMMETRIC</option></select></label>
      <label>算法<input id="fkAlg" value="SM4-GCM-128" readonly></label>
      <label>用途<input id="fkPurposes" value="ENCRYPT, DECRYPT"></label>
      <label>总量配额<input id="fkQuota" type="number" value="1000000"></label>
      <p class="hint">原型会自动把 app-archive 加入 ACL；真实实现需选择主体与权限。</p>`,
    onConfirm: () => {
      const name = $('#fkName').value.trim();
      if (!name) { toast('名称不能为空', true); return false; }
      if (db.keys.some((key) => key.name === name)) { toast('密钥名已存在', true); return false; }
      const type = $('#fkType').value;
      const key = {
        id: `kf-${hex(8)}`,
        name,
        type,
        alg: type === 'SYMMETRIC' ? 'SM4-GCM-128' : 'SM2',
        state: 'ACTIVE',
        activeVersion: 1,
        owner: 'ADMIN',
        createdAt: now(),
        purposes: $('#fkPurposes').value.split(',').map((item) => item.trim()).filter(Boolean),
        quota: { total: Number($('#fkQuota').value) || 1000000, window: 1000000, used: 0, windowUsed: 0, windowSeconds: 3600 },
        acl: [{ principal: 'app-archive', perms: type === 'SYMMETRIC' ? 'ENCRYPT, DECRYPT' : 'SIGN, VERIFY' }],
        versions: [{ v: 1, state: 'ACTIVE', at: now() }],
      };
      db.keys.unshift(key);
      state.selectedKeyId = key.id;
      addAudit('KEY_CREATE', key);
      toast(`已创建 ${name}（原型）`);
      showView('keys');
      return true;
    },
  });
  const typeSelect = $('#fkType');
  if (typeSelect) {
    typeSelect.addEventListener('change', () => {
      const symmetric = typeSelect.value === 'SYMMETRIC';
      $('#fkAlg').value = symmetric ? 'SM4-GCM-128' : 'SM2';
      $('#fkPurposes').value = symmetric ? 'ENCRYPT, DECRYPT' : 'SIGN, VERIFY';
    });
  }
}

function openCreateUser() {
  openModal({
    title: '创建用户',
    confirmText: '创建',
    body: `
      <label>用户名<input id="fuName" value="new-user"></label>
      <label>角色<select id="fuRole"><option value="USER">USER</option><option value="AUDITOR">AUDITOR</option></select></label>
      <label>初始口令<input id="fuPassword" value="Kf!Demo-2026"></label>
      <p class="hint">首次登录会强制改密；改角色/锁定会踢出全部会话。</p>`,
    onConfirm: () => {
      const username = $('#fuName').value.trim();
      if (!username) { toast('用户名不能为空', true); return false; }
      if (db.users.some((user) => user.username === username)) { toast('用户名已存在', true); return false; }
      db.users.push({ username, role: $('#fuRole').value, state: 'ACTIVE', last: '尚未登录' });
      toast(`已创建用户 ${username}（原型）`);
      renderUsers();
      return true;
    },
  });
}

function rotateKey(key) {
  const next = Math.max(...key.versions.map((version) => version.v)) + 1;
  key.versions.forEach((version) => {
    if (version.state === 'ACTIVE') version.state = 'DEPRECATED';
  });
  key.versions.unshift({ v: next, state: 'ACTIVE', at: now() });
  key.activeVersion = next;
  addAudit('KEY_ROTATE', key);
  toast(`已轮换到 v${next}（原型）`);
  renderAll();
}

function revokeKey(key) {
  openModal({
    title: '吊销密钥',
    confirmText: '确认吊销',
    danger: true,
    body: `<p>吊销 <strong>${esc(key.name)}</strong> 后，所有版本立即拒绝加密/解密/签名/验签，且不可恢复为 ACTIVE。</p>
      <p class="hint">真实实现会写审计 INTENT/RESULT，并失效 Redis 缓存。</p>`,
    onConfirm: () => {
      key.state = 'REVOKED';
      key.versions.forEach((version) => { if (version.state !== 'DESTROYED') version.state = 'RETIRED'; });
      addAudit('KEY_REVOKE', key);
      toast(`已吊销 ${key.name}`);
      renderAll();
      return true;
    },
  });
}

function destroyKey(key) {
  openModal({
    title: '销毁密钥',
    confirmText: '确认销毁',
    danger: true,
    body: `<p>销毁会删除包裹材料，仅保留元数据。请输入密钥名 <strong>${esc(key.name)}</strong> 确认：</p>
      <input id="fdConfirm" placeholder="${esc(key.name)}">`,
    onConfirm: () => {
      if ($('#fdConfirm').value !== key.name) { toast('确认名不匹配', true); return false; }
      key.state = 'DESTROYED';
      key.versions.forEach((version) => { version.state = 'DESTROYED'; });
      addAudit('KEY_DESTROY', key);
      toast(`已销毁 ${key.name}`);
      renderAll();
      return true;
    },
  });
}

function activateVersion(key, versionNumber) {
  key.versions.forEach((version) => {
    if (version.state === 'ACTIVE') version.state = 'DEPRECATED';
    if (version.v === versionNumber) version.state = 'ACTIVE';
  });
  key.activeVersion = versionNumber;
  addAudit('KEY_ACTIVATE_VERSION', key);
  toast(`已激活 v${versionNumber}（受控回滚，原型）`);
  renderAll();
}

function toast(message, bad = false) {
  const element = $('#toast');
  element.textContent = message;
  element.classList.remove('hidden');
  element.classList.toggle('bad', bad);
  window.clearTimeout(toast.timer);
  toast.timer = window.setTimeout(() => element.classList.add('hidden'), 2400);
}

/* events */
document.addEventListener('click', (event) => {
  const nav = event.target.closest('#sidebarNav [data-view]');
  if (nav) { showView(nav.dataset.view); return; }

  const link = event.target.closest('[data-view-link]');
  if (link) { showView(link.dataset.viewLink); return; }

  const quickCreate = event.target.closest('[data-quick="create-key"]');
  if (quickCreate) { openCreateKey(); return; }

  const keyOpen = event.target.closest('[data-key-open]');
  if (keyOpen) {
    state.selectedKeyId = keyOpen.dataset.keyOpen;
    showView('key-detail');
    return;
  }

  const keyAction = event.target.closest('[data-key-action]');
  if (keyAction) {
    const key = selectedKey();
    if (!key || state.role !== 'ADMIN') return;
    const action = keyAction.dataset.keyAction;
    if (action === 'rotate') rotateKey(key);
    if (action === 'revoke') revokeKey(key);
    if (action === 'destroy') destroyKey(key);
    if (action === 'activate') activateVersion(key, Number(keyAction.dataset.version));
    return;
  }

  const userReset = event.target.closest('[data-user-reset]');
  if (userReset) { toast(`已重置 ${userReset.dataset.userReset} 的口令（原型）`); return; }

  const tab = event.target.closest('[data-tab]');
  if (tab) {
    state.tab = tab.dataset.tab;
    $('#cryptoOutput').textContent = '尚未执行。';
    $('#cryptoMeta').innerHTML = '';
    renderCrypto();
    return;
  }
});

$('#roleSelect').addEventListener('change', (event) => setRole(event.target.value));
$('#logoutBtn').addEventListener('click', () => {
  state.role = null;
  $('#shell').classList.add('hidden');
  $('#loginScreen').classList.remove('hidden');
});
$('#createKeyBtn').addEventListener('click', openCreateKey);
$('#createUserBtn').addEventListener('click', openCreateUser);
$('#verifyAuditBtn').addEventListener('click', verifyAudit);
$('#cryptoTabRun').addEventListener('click', runCrypto);
$('#copyOutput').addEventListener('click', async () => {
  const text = $('#cryptoOutput').textContent;
  try {
    await navigator.clipboard.writeText(text);
    toast('已复制输出');
  } catch {
    toast('浏览器拒绝剪贴板访问', true);
  }
});
$('#keySearch').addEventListener('input', (event) => {
  state.keySearch = event.target.value;
  renderKeys();
});
$('#stateFilter').addEventListener('change', (event) => {
  state.keyState = event.target.value;
  renderKeys();
});
$('#auditAction').addEventListener('change', (event) => {
  state.auditAction = event.target.value;
  renderAudit();
});
$('#auditSearch').addEventListener('input', (event) => {
  state.auditSearch = event.target.value;
  renderAudit();
});
$('#modalClose').addEventListener('click', closeModal);
$('#modalCancel').addEventListener('click', closeModal);
$('#modalBackdrop').addEventListener('click', (event) => {
  if (event.target === $('#modalBackdrop')) closeModal();
});
$$('[data-demo-role]').forEach((button) => {
  button.addEventListener('click', () => setRole(button.dataset.demoRole));
});

/* initial: allow ?role=ADMIN&view=keys for review screenshots */
const initialParams = new URLSearchParams(window.location.search);
const initialRole = initialParams.get('role');
const initialView = initialParams.get('view');
if (initialView && viewTitles[initialView]) state.view = initialView;
if (['ADMIN', 'USER', 'AUDITOR'].includes(initialRole)) {
  setRole(initialRole);
  $('#toast').classList.add('hidden');
} else {
  $('#loginScreen').classList.remove('hidden');
}
