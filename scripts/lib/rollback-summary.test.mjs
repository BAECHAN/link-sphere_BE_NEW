// `node --test scripts/lib/rollback-summary.test.mjs` - ci.yml check job이 돌린다.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { describe, it } from 'node:test';
import { rollbackSummaryOf } from './rollback-summary.mjs';

const DEPLOYED = { functionName: 'my-api', region: 'ap-northeast-1', previous: '340', current: '341' };

describe('rollbackSummaryOf', () => {
  it('새 버전과 직전 버전을 알려 준다', () => {
    const summary = rollbackSummaryOf(DEPLOYED);

    assert.match(summary, /새 버전: 341/);
    assert.match(summary, /직전 버전: 340/);
  });

  it('직전 버전을 5번 불러 본 다음 그 버전으로 옮기는 명령을 준다', () => {
    const summary = rollbackSummaryOf(DEPLOYED);
    const invoke = summary.indexOf('aws lambda invoke --function-name my-api:340 ');
    const move = summary.indexOf('aws lambda update-alias --function-name my-api --name prod --function-version 340');
    const confirm = summary.indexOf('aws lambda get-alias --function-name my-api --name prod');

    assert.match(summary, /for i in 1 2 3 4 5; do/);
    assert.match(summary, /export AWS_REGION=ap-northeast-1/);
    assert.ok(invoke > 0 && invoke < move && move < confirm);
    // 지금 도는 버전으로 옮기는 명령이 섞이면 되돌려지지 않는다
    assert.doesNotMatch(summary, /my-api:341|--function-version 341/);
  });

  it('되돌리면 안 되는 경우를 명령보다 먼저 보여 준다', () => {
    const summary = rollbackSummaryOf(DEPLOYED);
    const command = summary.indexOf('```bash');

    for (const caution of ['DB 구조', '숨긴 글', 'FE를 먼저']) {
      const at = summary.indexOf(caution);

      assert.ok(at > 0 && at < command, `"${caution}"이 명령보다 앞에 없다`);
    }
  });

  it('되돌린 뒤 deploy-drift 이슈를 따르지 말라고 알려 준다', () => {
    assert.match(rollbackSummaryOf(DEPLOYED), /deploy-drift/);
  });

  for (const [name, previous] of [
    ['빈 값이면', ''],
    ['없으면', undefined],
    ['CLI가 None을 주면', 'None'],
  ]) {
    it(`직전 버전이 ${name} 읽지 못했다고 적고 명령을 주지 않는다`, () => {
      const summary = rollbackSummaryOf({ ...DEPLOYED, previous });

      assert.match(summary, /직전 버전을 읽지 못했다/);
      assert.doesNotMatch(summary, /update-alias/);
    });
  }

  it('직전 버전이 새 버전과 같으면 되돌릴 곳이 아니라고 적고 명령을 주지 않는다', () => {
    const summary = rollbackSummaryOf({ ...DEPLOYED, previous: '341' });

    assert.match(summary, /이미 341/);
    assert.doesNotMatch(summary, /update-alias/);
  });
});

describe('deploy.yml', () => {
  const workflow = readFileSync(new URL('../../.github/workflows/deploy.yml', import.meta.url), 'utf8');

  // 승격한 뒤에 읽으면 방금 올린 버전이 나온다
  it('직전 버전은 승격하기 전에 읽는다', () => {
    const read = workflow.indexOf('aws lambda get-alias');
    const promote = workflow.indexOf('aws lambda update-alias');

    assert.ok(read > 0 && read < promote);
  });

  it('되돌리기 안내가 실패해도 배포는 실패하지 않는다', () => {
    const step = workflow.split(/\n {6}- /).find((text) => text.includes('node scripts/rollback-summary.mjs'));

    assert.ok(step, '되돌리기 명령을 출력하는 스텝이 없다');
    assert.match(step, /\n {8}continue-on-error: true\n/);
  });
});
