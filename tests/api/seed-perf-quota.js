import { adminToken, createSm4Key, createUser } from './lib/fixtures.js';

const quota = Number(process.env.KEYFORGE_PERF_QUOTA || 20);
const admin = await adminToken();
const user = await createUser(admin, 'USER');
const key = await createSm4Key(admin, user, {
  name: `kf-perf-quota-${Date.now()}`,
  quota: { totalOps: quota },
});

process.stdout.write(`${JSON.stringify({ token: user.token, keyId: key.id, quota }, null, 2)}\n`);
