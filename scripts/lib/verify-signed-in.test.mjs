// `node --test scripts/lib/verify-signed-in.test.mjs` - ci.yml check job이 돌린다.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { describe, it } from 'node:test';
import { fileURLToPath } from 'node:url';
import { verifySignedIn } from './verify-signed-in.mjs';

const EMAIL = 'demo@example.com';
const PASSWORD = 'not-a-real-password';
const ACCESS_TOKEN = 'access-token-value';
const REFRESH_TOKEN = 'refresh-token-value';
const REFRESH_COOKIE = `__Host-refreshToken=${REFRESH_TOKEN}`;

const READ_PATHS = [
  '/api/auth/account',
  '/api/bookmark/folders',
  '/api/bookmark/folders/all/posts',
  '/api/notifications',
  '/api/notifications/summary',
  '/api/comment/my',
];

function respond(statusCode, body, cookies = []) {
  return { statusCode, headers: {}, cookies, body: JSON.stringify(body) };
}

/** 로그인·읽기·로그아웃을 흉내 내는 서버. overrides의 경로는 정해 준 응답을 준다. */
function createServer(overrides = {}) {
  const events = [];
  let signedIn = false;

  function invoke(event) {
    events.push(event);

    const path = event.rawPath;

    if (overrides[path]) {
      return overrides[path](event);
    }

    if (path === '/api/auth/login') {
      signedIn = true;

      return respond(200, { data: { accessToken: ACCESS_TOKEN } }, [`${REFRESH_COOKIE}; Path=/; Secure; HttpOnly`]);
    }

    if (path === '/api/auth/logout') {
      signedIn = !event.cookies?.includes(REFRESH_COOKIE);

      return respond(200, {});
    }

    if (!signedIn || event.headers['x-access-token'] !== ACCESS_TOKEN) {
      return respond(401, { code: 'TOKEN_EXPIRED' });
    }

    return respond(200, { data: path === '/api/auth/account' ? { email: EMAIL } : {} });
  }

  return { events, invoke, isSignedIn: () => signedIn };
}

function verify(server, options = {}) {
  const lines = [];
  const masked = [];
  const failures = verifySignedIn({
    invoke: server.invoke,
    email: EMAIL,
    password: PASSWORD,
    mask: (value) => masked.push(value),
    log: (line) => lines.push(line),
    ...options,
  });

  return { failures, lines, masked };
}

describe('verifySignedIn', () => {
  it('로그인해서 모두 읽히고 로그아웃되면 실패가 없다', () => {
    const server = createServer();
    const { failures } = verify(server);

    assert.deepEqual(failures, []);
    assert.equal(server.isSignedIn(), false);

    const paths = server.events.map((event) => event.rawPath);

    for (const path of READ_PATHS) {
      assert.ok(paths.includes(path), `${path}를 읽지 않았다`);
    }
  });

  it('읽기와 로그아웃만 보내고 글이나 북마크를 바꾸는 요청은 보내지 않는다', () => {
    const server = createServer();

    verify(server);

    const writes = server.events
      .filter((event) => event.requestContext.http.method !== 'GET')
      .map((event) => event.rawPath);

    assert.deepEqual(writes, ['/api/auth/login', '/api/auth/logout']);
  });

  it('로그인이 401이면 비밀값을 보라고 알리고 더 부르지 않는다', () => {
    const server = createServer({
      '/api/auth/login': () => respond(401, { code: 'INVALID_CREDENTIALS' }),
    });
    const { failures } = verify(server);

    assert.equal(failures.length, 1);
    assert.match(failures[0], /401 INVALID_CREDENTIALS/);
    assert.match(failures[0], /DEMO_PASSWORD/);
    assert.equal(server.events.length, 1);
  });

  it('로그인 응답에 토큰이나 쿠키가 없으면 실패한다', () => {
    const withoutToken = createServer({
      '/api/auth/login': () => respond(200, { data: {} }, [REFRESH_COOKIE]),
    });
    const withoutCookie = createServer({
      '/api/auth/login': () => respond(200, { data: { accessToken: ACCESS_TOKEN } }),
    });

    assert.match(verify(withoutToken).failures.join(), /accessToken/);
    assert.match(verify(withoutCookie).failures.join(), /refreshToken/);
  });

  for (const path of READ_PATHS) {
    it(`${path}가 500이면 실패하고 로그아웃은 보낸다`, () => {
      const server = createServer({ [path]: () => respond(500, { code: 'INTERNAL_SERVER_ERROR' }) });
      const { failures } = verify(server);

      assert.ok(failures.some((failure) => /500 INTERNAL_SERVER_ERROR/.test(failure)));
      assert.equal(server.isSignedIn(), false);
    });
  }

  it('부르는 것 자체가 실패해도 로그아웃은 보낸다', () => {
    const server = createServer({
      '/api/notifications': () => {
        throw new Error('연결이 끊김');
      },
    });
    const { failures } = verify(server);

    assert.equal(failures.length, 1);
    assert.match(failures[0], /연결이 끊김/);
    assert.equal(server.isSignedIn(), false);
  });

  it('함수가 오류로 끝나 상태 코드가 없으면 실패한다', () => {
    const server = createServer({ '/api/comment/my': () => ({ errorMessage: 'Task timed out' }) });

    assert.equal(verify(server).failures.length, 1);
  });

  it('내 정보가 다른 회원의 것이면 실패하고, 그 이메일은 적지 않는다', () => {
    const server = createServer({
      '/api/auth/account': () =>
        server.isSignedIn()
          ? respond(200, { data: { email: 'someone@example.com' } })
          : respond(401, { code: 'TOKEN_EXPIRED' }),
    });
    const { failures } = verify(server);

    assert.equal(failures.length, 1);
    assert.match(failures[0], /다른 회원/);
    assert.doesNotMatch(failures[0], /someone@example\.com/);
  });

  it('로그아웃했는데 같은 토큰이 계속 통하면 실패한다', () => {
    const server = createServer({ '/api/auth/logout': () => respond(200, {}) });
    const { failures } = verify(server);

    assert.equal(failures.length, 1);
    assert.match(failures[0], /로그아웃/);
  });

  it('비밀번호가 비어 있으면 부르지 않고 실패한다', () => {
    const server = createServer();
    const { failures } = verify(server, { password: '' });

    assert.equal(failures.length, 1);
    assert.match(failures[0], /DEMO_PASSWORD/);
    assert.equal(server.events.length, 0);
  });

  it('토큰을 가리고, 로그와 실패 문구에 비밀번호와 토큰을 적지 않는다', () => {
    const server = createServer({
      '/api/bookmark/folders': () => respond(500, { code: 'INTERNAL_SERVER_ERROR', message: ACCESS_TOKEN }),
    });
    const { failures, lines, masked } = verify(server);
    const output = [...failures, ...lines].join('\n');

    assert.deepEqual(masked, [ACCESS_TOKEN, REFRESH_TOKEN]);

    for (const secret of [PASSWORD, ACCESS_TOKEN, REFRESH_TOKEN]) {
      assert.ok(!output.includes(secret));
    }
  });
});

// 실제 스크립트를 가짜 aws 명령으로 돌린다. 배포 로그는 공개되므로 부르다 실패해도 무엇이 찍히는지 본다.
describe('scripts/verify-signed-in.mjs', () => {
  function runWith(fakeAWS) {
    const binDir = fs.mkdtempSync(path.join(os.tmpdir(), 'fake-aws-'));

    fs.writeFileSync(path.join(binDir, 'aws'), `#!/bin/bash\n${fakeAWS}\n`, { mode: 0o755 });

    try {
      const { status, stdout, stderr } = spawnSync(
        process.execPath,
        [fileURLToPath(new URL('../verify-signed-in.mjs', import.meta.url))],
        {
          encoding: 'utf8',
          env: {
            PATH: `${binDir}:${process.env.PATH}`,
            DEMO_EMAIL: EMAIL,
            DEMO_PASSWORD: PASSWORD,
            FUNCTION_NAME: 'my-api',
            VERSION: '341',
          },
        }
      );

      return { status, output: stdout + stderr };
    } finally {
      fs.rmSync(binDir, { recursive: true, force: true });
    }
  }

  it('AWS가 거절하면 오류 이름만 적고 멈춘다', () => {
    const { status, output } = runWith(
      'echo "aws: [ERROR]: An error occurred (AccessDeniedException) when calling the Invoke operation: User: arn:aws:sts::111122223333:role" >&2; exit 254'
    );

    assert.equal(status, 1);
    assert.match(output, /AccessDeniedException/);
    assert.doesNotMatch(output, /arn:aws|111122223333/);
  });

  it('응답이 깨져 읽지 못하면 그 내용을 적지 않고 멈춘다', () => {
    // 마지막 인자가 응답을 쓸 파일이다
    const { status, output } = runWith(`echo '${ACCESS_TOKEN}' > "\${@: -1}"`);

    assert.equal(status, 1);
    assert.match(output, /응답을 읽지 못함/);
    assert.ok(!output.includes(ACCESS_TOKEN.slice(0, 6)));
  });
});
