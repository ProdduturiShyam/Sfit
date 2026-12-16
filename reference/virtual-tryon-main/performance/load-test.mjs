#!/usr/bin/env node
/**
 * Concurrent HTTP Load & Latency Benchmark for SFit Spring Boot Backend.
 * Runs against BASE_URL (default http://localhost:5000) or spawns the built JAR with --spawn.
 */
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const rootDir = path.resolve(__dirname, '..');

const shouldSpawn = process.argv.includes('--spawn');
const port = Number(process.env.PERF_PORT || (shouldSpawn ? 5055 : 5000));
const baseUrl = process.env.BASE_URL || `http://127.0.0.1:${port}`;
const concurrency = Number(process.env.PERF_CONCURRENCY || 20);
const totalRequestsPerScenario = Number(process.env.PERF_REQUESTS || 120);
const maxP95Ms = Number(process.env.PERF_MAX_P95_MS || 500);

function findJar() {
  const targetDir = path.join(rootDir, 'backend-spring', 'target');
  if (!fs.existsSync(targetDir)) return null;
  const jars = fs
    .readdirSync(targetDir)
    .filter((f) => f.endsWith('.jar') && !f.endsWith('.jar.original'));
  return jars.length > 0 ? path.join(targetDir, jars[0]) : null;
}

async function waitForHealth(url, timeoutMs = 45000) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    try {
      const res = await fetch(`${url}/api/health`);
      if (res.ok) return;
    } catch {
      // retry
    }
    await new Promise((r) => setTimeout(r, 400));
  }
  throw new Error(`Backend at ${url} did not become healthy within ${timeoutMs}ms`);
}

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1);
  return sorted[idx];
}

async function runScenario(name, fn) {
  const latencies = [];
  let failures = 0;
  let nextIdx = 0;

  const startAll = performance.now();
  const workers = Array.from({ length: concurrency }, async () => {
    while (true) {
      const current = nextIdx++;
      if (current >= totalRequestsPerScenario) break;
      const t0 = performance.now();
      try {
        const ok = await fn(current);
        const dt = performance.now() - t0;
        latencies.push(dt);
        if (!ok) failures++;
      } catch {
        latencies.push(performance.now() - t0);
        failures++;
      }
    }
  });

  await Promise.all(workers);
  const totalSec = (performance.now() - startAll) / 1000;

  latencies.sort((a, b) => a - b);
  const avg = latencies.reduce((a, b) => a + b, 0) / latencies.length;
  const p50 = percentile(latencies, 50);
  const p95 = percentile(latencies, 95);
  const p99 = percentile(latencies, 99);
  const rps = totalRequestsPerScenario / totalSec;

  console.log(
    `[PERF] ${name.padEnd(24)} | reqs=${totalRequestsPerScenario} conc=${concurrency} | ` +
      `rps=${rps.toFixed(1)} | avg=${avg.toFixed(1)}ms p50=${p50.toFixed(1)}ms ` +
      `p95=${p95.toFixed(1)}ms p99=${p99.toFixed(1)}ms | failures=${failures}`
  );

  return { name, failures, p95, rps };
}

let serverProc = null;
try {
  if (shouldSpawn) {
    const jar = findJar();
    if (!jar) {
      throw new Error('Built Spring Boot JAR not found in backend-spring/target. Run mvn package first.');
    }
    console.log(`[PERF] Starting Spring Boot server from ${path.basename(jar)} on port ${port}...`);
    serverProc = spawn('java', ['-jar', jar], {
      cwd: path.join(rootDir, 'backend-spring'),
      env: {
        ...process.env,
        PORT: String(port),
        RATE_LIMIT_ENABLED: 'false',
        TRYON_MOCK_ENABLED: 'true',
        JWT_SECRET: 'perf-benchmark-jwt-secret-key-32-chars'
      },
      stdio: ['ignore', 'pipe', 'pipe']
    });
    await waitForHealth(baseUrl);
    // Warm up JIT & caches once before steady-state load measurement
    await fetch(`${baseUrl}/api/health`);
    await fetch(`${baseUrl}/api/products?sort=price-low`);
    await fetch(`${baseUrl}/api/chatbot`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message: 'Show shirts under 1000' })
    });
  } else {
    await waitForHealth(baseUrl, 5000);
  }

  const results = [];
  let loggedProductFailure = false;
  results.push(
    await runScenario('GET /api/health', async () => {
      const res = await fetch(`${baseUrl}/api/health`);
      return res.status === 200;
    })
  );

  results.push(
    await runScenario('GET /api/products', async () => {
      const res = await fetch(`${baseUrl}/api/products?sort=price-low`);
      if (res.status !== 200) {
        if (!loggedProductFailure) {
          loggedProductFailure = true;
          console.error('[PERF DEBUG] /api/products status:', res.status, await res.text());
        }
        return false;
      }
      const body = await res.json();
      const ok = body.success === true && body.count >= 13;
      if (!ok && !loggedProductFailure) {
        loggedProductFailure = true;
        console.error('[PERF DEBUG] /api/products unexpected body:', JSON.stringify(body).slice(0, 300));
      }
      return ok;
    })
  );

  results.push(
    await runScenario('POST /api/chatbot', async () => {
      const res = await fetch(`${baseUrl}/api/chatbot`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ message: 'Show shirts under 1000' })
      });
      return res.status === 200;
    })
  );

  const bad = results.filter((r) => r.failures > 0 || r.p95 > maxP95Ms);
  if (bad.length > 0) {
    console.error(`[PERF] Threshold violation(s) (max p95=${maxP95Ms}ms, 0 failures):`, bad);
    process.exitCode = 1;
  } else {
    console.log(`[PERF] All scenarios passed within p95 <= ${maxP95Ms}ms and 0 failures.`);
  }
} finally {
  if (serverProc) {
    serverProc.kill('SIGKILL');
  }
  process.exit(process.exitCode ?? 0);
}
