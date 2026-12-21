// `node --test scripts/lib/verified-code.test.mjs` - ci.yml check job이 돌린다.
// 판정 사례는 FE src/test/scripts/verified-code.test.ts, 워크플로 사례는 FE src/test/scripts/deploy-workflow.test.ts와 같다.
// 판정 규칙을 고치면 두 곳을 함께 고친다.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { describe, it } from 'node:test';
import { artifactNameOf, findTrustedRecord, fingerprintOf } from './verified-code.mjs';

const REPOSITORY_ID = 100;

/** `git ls-tree -r -z HEAD`의 출력을 흉내 낸다 */
function treeOf(files, mode = '100644') {
  return Object.entries(files)
    .map(([file, hash]) => `${mode} blob ${hash}\t${file}\0`)
    .join('');
}

const BASE = { 'build.gradle.kts': 'b1', 'src/main/App.kt': 'm1', '문서/이름 띄움.md': 'k1' };

describe('fingerprintOf', () => {
  it('같은 파일이면 같은 지문이다', () => {
    assert.equal(fingerprintOf(treeOf(BASE)), fingerprintOf(treeOf({ ...BASE })));
  });

  for (const [name, tree] of [
    ['내용이 바뀐 파일', treeOf({ ...BASE, 'src/main/App.kt': 'm2' })],
    ['더해진 파일', treeOf({ ...BASE, 'src/main/New.kt': 'n1' })],
    ['없어진 파일', treeOf({ 'build.gradle.kts': 'b1', 'src/main/App.kt': 'm1' })],
    ['이름만 바뀐 파일', treeOf({ 'build.gradle.kts': 'b1', 'src/main/Main.kt': 'm1', '문서/이름 띄움.md': 'k1' })],
    ['바뀐 실행 권한', treeOf(BASE, '100755')],
    ['문서만 바뀐 파일', treeOf({ ...BASE, '문서/이름 띄움.md': 'k2' })],
  ]) {
    it(`${name}이 있으면 지문이 다르다`, () => {
      assert.notEqual(fingerprintOf(tree), fingerprintOf(treeOf(BASE)));
    });
  }

  it('파일 목록이 비면 던진다(빈 지문끼리 같다고 보지 않는다)', () => {
    assert.throws(() => fingerprintOf(''));
  });
});

describe('findTrustedRecord', () => {
  const name = artifactNameOf('abc');
  const record = { name, expired: false, workflow_run: { id: 1, head_repository_id: REPOSITORY_ID } };

  it('이 저장소의 실행이 올린 기록을 찾는다', () => {
    assert.equal(findTrustedRecord([record], name, REPOSITORY_ID), record);
  });

  for (const [label, artifacts] of [
    ['기록이 없으면', []],
    ['만료됐으면', [{ ...record, expired: true }]],
    ['fork의 실행이 올렸으면', [{ ...record, workflow_run: { id: 1, head_repository_id: 999 } }]],
    ['어느 실행인지 모르면', [{ ...record, workflow_run: null }]],
    ['이름이 다르면', [{ ...record, name: artifactNameOf('abcd') }]],
  ]) {
    it(`${label} 믿지 않는다`, () => {
      assert.equal(findTrustedRecord(artifacts, name, REPOSITORY_ID), undefined);
    });
  }
});

/**
 * 워크플로 파일에서 한 job의 스텝을 읽는다. 외부 패키지 없이 돌리려고 YAML 전체가 아니라 이 저장소 워크플로의 모양
 * (job은 2칸, 스텝은 `      - `, 스텝의 키는 8칸)만 읽는다. 스텝의 바로 아래 키(name·id·if·run·uses·continue-on-error)만
 * 돌려주고, `run: |`이면 이어진 줄을 합친다. 모양이 달라 job이나 스텝을 못 찾으면 던진다.
 */
function stepsOf(file, job) {
  const lines = readFileSync(new URL(`../../.github/workflows/${file}`, import.meta.url), 'utf8').split('\n');
  const start = lines.indexOf(`  ${job}:`);

  assert.notEqual(start, -1, `${file}에 ${job} job이 없다`);

  const end = lines.findIndex((line, index) => index > start && /^ {0,2}\S/.test(line));
  const body = lines.slice(start + 1, end === -1 ? undefined : end);
  const steps = [];
  let blockKey = null;

  for (const line of body) {
    const item = line.match(/^ {6}- (\S[^:]*):\s?(.*)$/);
    const key = line.match(/^ {8}(\S[^:]*):\s?(.*)$/);

    if (item) {
      steps.push({});
    }

    const match = item ?? key;

    if (match && steps.length > 0) {
      const [, name, value] = match;

      steps.at(-1)[name] = value === '|' ? '' : value;
      blockKey = value === '|' ? name : null;
    } else if (blockKey && /^ {10}/.test(line)) {
      steps.at(-1)[blockKey] += `${line.trim()}\n`;
    } else if (!/^\s*(#.*)?$/.test(line)) {
      blockKey = null;
    }
  }

  assert.ok(steps.length > 0, `${file} ${job} job의 스텝을 읽지 못했다`);

  return steps;
}

const SKIP_IF = "steps.verified-code.outputs.verified != 'true'";

describe('배포 전 재검사 건너뛰기', () => {
  const deploySteps = stepsOf('deploy.yml', 'test');
  const checkSteps = stepsOf('ci.yml', 'check');
  const skippable = deploySteps.filter((step) => step.if === SKIP_IF);

  it('건너뛰는 스텝은 JDK·캐시·Gradle 셋이고, 운영에 실행할 SQL 확인은 늘 돈다', () => {
    assert.deepEqual(
      skippable.map((step) => step.name),
      ['Set up JDK 17', 'Cache Gradle packages', 'Ktlint check, test, integration test & Build Shadow JAR']
    );

    const pending = deploySteps.find((step) => step.id === 'pending');

    assert.ok(pending, '운영에 실행할 SQL 확인 스텝이 없다');
    assert.equal(pending.if, undefined);
  });

  // 배포가 건너뛰는 검사를 PR이 하지 않으면, 한 번도 하지 않은 검사를 한 것으로 친다
  it('건너뛰는 검사 명령은 PR 검사에서도 조건 없이 돈다', () => {
    const commands = skippable.filter((step) => step.run !== undefined);

    assert.ok(commands.length > 0);

    for (const { run } of commands) {
      const same = checkSteps.find((step) => step.run === run);

      assert.ok(same, `ci.yml check에 "${run}"이 없다`);
      assert.equal(same.if, undefined);
      assert.equal(same['continue-on-error'], undefined);
    }
  });

  it('검사 기록 확인은 push에만 돌고, 실패해도 전부 검사하는 쪽으로 간다', () => {
    const check = deploySteps.find((step) => step.id === 'verified-code');

    assert.equal(check.if, "github.event_name == 'push'");
    assert.equal(check['continue-on-error'], 'true');
    assert.equal(check.run, 'node scripts/verified-code.mjs --check');
  });

  // 검사를 건너뛴 배포에서는 JAR만 만드는 deploy 작업이 캐시를 처음 저장하게 되고, ktlint가 빠진 채로 굳는다
  it('deploy 작업은 Gradle 캐시를 받기만 하고 저장하지 않는다', () => {
    const cache = stepsOf('deploy.yml', 'deploy').find((step) => step.name === 'Cache Gradle packages');

    assert.ok(cache, 'deploy 작업에 캐시 스텝이 없다');
    assert.match(cache.uses, /^actions\/cache\/restore@/);
  });

  // 앞 스텝이 실패하면 job이 멈추므로, 기록이 맨 끝에 있어야 모든 검사를 통과한 코드만 기록된다
  it('PR 검사는 모든 스텝을 통과한 뒤 맨 끝에서 기록을 남긴다', () => {
    const [record, upload] = checkSteps.slice(-2);

    assert.equal(record.id, 'verified-code');
    assert.equal(record.if, undefined);
    assert.equal(record.run, 'node scripts/verified-code.mjs --record');
    assert.match(upload.uses, /^actions\/upload-artifact@/);
    assert.equal(upload.if, "steps.verified-code.outcome == 'success'");
  });
});
