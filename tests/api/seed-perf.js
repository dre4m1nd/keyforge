import { adminToken, createSm4Key, createUser } from './lib/fixtures.js';

const admin = await adminToken();
const user = await createUser(admin, 'USER');
const key = await createSm4Key(admin, user, {
  name: `kf-perf-${Date.now()}`,
  quota: { totalOps: 10000000, windowOps: 1000000, windowSeconds: 3600 },
});

process.stdout.write(`${JSON.stringify({ token: user.token, keyId: key.id, username: user.username }, null, 2)}\n`);
