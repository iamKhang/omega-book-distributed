// Máy chủ thật cho e2e: biên dịch omega-book-server (kèm test), chạy E2eServer (PostgreSQL trong
// Testcontainers + db/test-data.sql) ở cổng OMEGA_E2E_PORT (mặc định 8080). Cần Java 21, Maven, Docker.
// Playwright tự chạy script này (playwright.config.ts, webServer); chạy tay: npm run e2e:server.
import { spawn, spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { delimiter, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(fileURLToPath(new URL('../..', import.meta.url)));
const server = join(root, 'omega-book-server');
const classpathFile = join(server, 'target', 'e2e-classpath.txt');

if (!process.env.OMEGA_E2E_SKIP_BUILD) {
  console.log('[e2e-server] Biên dịch omega-book-server (mvn test-compile)...');
  const build = spawnSync(
    'mvn',
    [
      '-B',
      '-q',
      '-pl',
      'omega-book-server',
      '-am',
      'test-compile',
      'dependency:build-classpath',
      '-Dmdep.outputFile=target/e2e-classpath.txt',
      '-Dmdep.includeScope=test',
    ],
    { cwd: root, stdio: 'inherit' },
  );
  if (build.status !== 0) {
    console.error('[e2e-server] mvn lỗi');
    process.exit(build.status ?? 1);
  }
}

const classpath = [
  join(server, 'target', 'test-classes'),
  join(server, 'target', 'classes'),
  readFileSync(classpathFile, 'utf8').trim(),
].join(delimiter);

const java = spawn('java', ['-cp', classpath, 'com.omegabook.server.support.E2eServer'], {
  cwd: server,
  stdio: 'inherit',
  env: { ...process.env, OMEGA_E2E_PORT: process.env.OMEGA_E2E_PORT ?? '8080' },
});
const stop = () => java.kill('SIGTERM');
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
java.on('exit', (code) => process.exit(code ?? 0));
