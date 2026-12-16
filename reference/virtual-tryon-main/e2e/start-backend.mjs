import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const rootDir = path.resolve(__dirname, '..');
const backendDir = path.join(rootDir, 'backend-spring');
const targetDir = path.join(backendDir, 'target');
const logPath = path.join(__dirname, '.backend.log');

const jars = fs.existsSync(targetDir)
  ? fs.readdirSync(targetDir).filter((f) => f.endsWith('.jar') && !f.endsWith('.jar.original'))
  : [];

if (jars.length === 0) {
  console.error('No Spring Boot JAR found in backend-spring/target. Run mvn package first.');
  process.exit(1);
}

const jarPath = path.join(targetDir, jars[0]);
fs.writeFileSync(logPath, '', 'utf8');
const logStream = fs.createWriteStream(logPath, { flags: 'a' });

const child = spawn('java', ['-jar', jarPath], {
  cwd: backendDir,
  env: {
    ...process.env,
    PORT: '5000',
    TRYON_MOCK_ENABLED: 'true',
    RATE_LIMIT_ENABLED: 'false',
    JWT_SECRET: 'e2e-test-jwt-secret-key-32-chars-minimum'
  },
  stdio: ['ignore', 'pipe', 'pipe']
});

child.stdout.on('data', (chunk) => {
  process.stdout.write(chunk);
  logStream.write(chunk);
});

child.stderr.on('data', (chunk) => {
  process.stderr.write(chunk);
  logStream.write(chunk);
});

const cleanup = () => {
  child.kill();
  logStream.end();
};

process.on('SIGINT', cleanup);
process.on('SIGTERM', cleanup);
child.on('exit', (code) => process.exit(code ?? 0));
