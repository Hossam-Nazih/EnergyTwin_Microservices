/**
 * Gateway load test (zero dependencies, Node 22+).
 * Usage: node tests/load-test.mjs [baseUrl=http://localhost:8080] [concurrency=10] [requests=100]
 */
// only the local gateway is a valid target unless LOAD_ALLOW_REMOTE=1 is set on purpose
const target = new URL(process.argv[2] || 'http://localhost:8080');
const localHosts = ['localhost', '127.0.0.1', '[::1]'];
if (!['http:', 'https:'].includes(target.protocol) || (!localHosts.includes(target.hostname) && process.env.LOAD_ALLOW_REMOTE !== '1')) {
  throw new Error('Refusing to load-test ' + target.origin + ' (set LOAD_ALLOW_REMOTE=1 to allow a remote host)');
}
const baseUrl = target.origin;
const concurrency = Number(process.argv[3] || 10);
const totalRequests = Number(process.argv[4] || 100);
const username = process.env.LOAD_USER || 'loadtester';
const password = process.env.LOAD_PASSWORD || 'loadtest-pass-123';

async function authenticate() {
  await fetch(`${baseUrl}/api/auth/register`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, email: `${username}@example.com`, password }),
  }).catch(() => {});

  const res = await fetch(`${baseUrl}/api/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  if (!res.ok) throw new Error(`Login failed: HTTP ${res.status}`);
  const data = await res.json();
  return data.accessToken;
}

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1);
  return sorted[idx];
}

async function main() {
  console.log(`Target: ${baseUrl} | concurrency=${concurrency} | totalRequests=${totalRequests}`);
  const token = await authenticate();
  const headers = { Authorization: `Bearer ${token}` };

  const latencies = [];
  let errors = 0;
  let nextIdx = 0;
  const startedAt = performance.now();

  async function worker() {
    while (true) {
      const idx = nextIdx++;
      if (idx >= totalRequests) break;
      const endpoint = idx % 2 === 0 ? '/api/thresholds' : '/api/alerts?page=0&size=20';
      const t0 = performance.now();
      try {
        const r = await fetch(`${baseUrl}${endpoint}`, { headers });
        await r.arrayBuffer();
        if (!r.ok) errors++;
      } catch {
        errors++;
      }
      latencies.push(performance.now() - t0);
    }
  }

  await Promise.all(Array.from({ length: concurrency }, () => worker()));
  const elapsedSec = (performance.now() - startedAt) / 1000;
  latencies.sort((a, b) => a - b);

  console.log('--- Load Test Results ---');
  console.log(`Total:      ${totalRequests}`);
  console.log(`Errors:     ${errors} (${((errors / totalRequests) * 100).toFixed(2)}%)`);
  console.log(`Throughput: ${(totalRequests / elapsedSec).toFixed(2)} req/s`);
  console.log(`p50:        ${percentile(latencies, 50).toFixed(1)} ms`);
  console.log(`p95:        ${percentile(latencies, 95).toFixed(1)} ms`);
  console.log(`p99:        ${percentile(latencies, 99).toFixed(1)} ms`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});

