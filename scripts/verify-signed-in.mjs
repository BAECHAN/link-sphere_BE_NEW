// `node scripts/verify-signed-in.mjs` - deploy.yml deploy job이 새 버전을 공개하기 바로 전에 돈다.
//
// 데모 계정으로 로그인해 로그인한 사용자가 쓰는 조회를 새 버전에 직접 보낸다. 하나라도 실패하면 종료 코드 1이라 공개되지 않는다.
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { verifySignedIn } from './lib/verify-signed-in.mjs';

const { DEMO_EMAIL, DEMO_PASSWORD, FUNCTION_NAME, VERSION } = process.env;

// 요청에는 비밀번호가, 응답에는 토큰이 들어 있어 끝나면 지운다
const workDir = fs.mkdtempSync(path.join(os.tmpdir(), 'verify-signed-in-'));

// 배포 로그가 공개라 AWS가 준 오류 문구(계정 번호가 들 수 있다)와 응답 내용은 적지 않고 오류 이름만 남긴다
function callLambda(eventFile, responseFile) {
  const { status, stderr } = spawnSync(
    'aws',
    [
      'lambda',
      'invoke',
      '--function-name',
      `${FUNCTION_NAME}:${VERSION}`,
      '--payload',
      `fileb://${eventFile}`,
      responseFile,
    ],
    { encoding: 'utf8' }
  );

  if (status !== 0) {
    const code = stderr?.match(/An error occurred \((\w+)\)/)?.[1] ?? `종료 코드 ${status}`;

    throw new Error(`AWS 오류 ${code}`);
  }
}

function invoke(event) {
  const eventFile = path.join(workDir, 'event.json');
  const responseFile = path.join(workDir, 'response.json');

  fs.writeFileSync(eventFile, JSON.stringify(event));
  callLambda(eventFile, responseFile);

  try {
    return JSON.parse(fs.readFileSync(responseFile, 'utf8'));
  } catch {
    throw new Error('응답을 읽지 못함');
  }
}

let failures;

try {
  failures = verifySignedIn({
    invoke,
    email: DEMO_EMAIL,
    password: DEMO_PASSWORD,
    mask: (value) => console.log(`::add-mask::${value}`),
    log: console.log,
  });
} finally {
  fs.rmSync(workDir, { recursive: true, force: true });
}

if (failures.length > 0) {
  for (const failure of failures) {
    console.log(`::error::버전 ${VERSION} 로그인 검사 실패 - ${failure}`);
  }

  console.log('공개를 멈춘다. prod는 이전 버전을 그대로 가리킨다.');
  process.exit(1);
}

console.log('로그인한 사용자의 요청 확인 완료');
