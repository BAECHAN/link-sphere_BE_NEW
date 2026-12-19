// `node --test scripts/lib/unplanned-changes.test.mjs` - pr-body.yml이 본문을 검사하기 전에 돌린다.
// FE src/test/scripts/pr-body.test.ts의 `findUnplannedChangeProblems` 묶음과 같은 사례다. 규칙을 고치면 두 곳을 함께 고친다.
import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { findUnplannedChangeProblems } from './unplanned-changes.mjs';

const HEADER = '| 계획에 없던 변경 | 판정 | 이유·승인 |\n| --- | --- | --- |';

const planBody = (content) =>
  `## 계획 대비 구현\n\n| 계획 항목 | 판정 |\n| --- | --- |\n| 검사 추가 | 구현됨 |\n\n${content}\n\n## Test plan\n\n- [x] ./gradlew test\n`;
const rows = (...lines) => planBody([HEADER, ...lines].join('\n'));

/** 문제가 patterns와 같은 수이고 차례대로 맞는지 본다 */
function assertProblems(body, ...patterns) {
  const problems = findUnplannedChangeProblems(body);

  assert.equal(problems.length, patterns.length, problems.join('\n'));
  patterns.forEach((pattern, index) => assert.match(problems[index], pattern));
}

describe('findUnplannedChangeProblems', () => {
  it('계획 대비 구현 절이 없는 본문은 보지 않는다', () => {
    assertProblems('## Summary\n\n- 오타 수정\n\n## Test plan\n\n- [x] 없음\n');
    assertProblems('');
    assertProblems(null);
  });

  it('필수(이유)·보강·승인됨(시각) 행은 통과한다', () => {
    assertProblems(
      rows(
        '| `A.kt` — 빈 목록 처리 | 필수 | 새 조회가 빈 배열을 돌려줌 |',
        '| `docs/A.md` 줄 번호 | 보강 |  |',
        '| `B.kt` 캐시 | **승인됨** | 대화 12-15 14:20 |',
        '| `C.kt` 문구 | 승인됨 | `대화 14:20` 질문 카드 |',
        '| `a \\| b` 조건 | 보강 | 테스트만 |'
      )
    );
  });

  for (const line of [
    '계획에 없던 변경: 없음',
    '**계획에 없던 변경**: 없음.',
    '- **계획에 없던 변경:** 없음',
  ]) {
    it(`"${line}" 한 줄이면 표가 없어도 통과한다`, () => {
      assertProblems(planBody(line));
    });
  }

  for (const [name, body] of [
    ['아무 언급이 없는 본문', planBody('이탈 0 · 미구현 0')],
    ['불릿으로 적은 옛 형식', planBody('**계획에 없던 변경**\n\n- `A.kt` 정리')],
    ['없음이 아닌 한 줄', planBody('계획에 없던 변경: 없음을 확인하지 못함')],
    ['다른 절에만 있는 표', `${planBody('이탈 0')}\n## 기타\n\n${HEADER}\n| a | 보강 | |\n`],
    ['코드 블록 안의 표', planBody(`\`\`\`\n${HEADER}\n| a | 보강 | |\n\`\`\``)],
    ['주석 안의 표', planBody(`<!--\n${HEADER}\n| a | 보강 | |\n-->`)],
  ]) {
    it(`${name}은 표가 없다고 본다`, () => {
      assertProblems(body, /"계획에 없던 변경" 표가 없습니다/);
    });
  }

  it('머리글만 있는 표는 행이 없다고 본다', () => {
    assertProblems(rows(), /행이 없습니다/);
    assertProblems(rows('|  |  |  |'), /행이 없습니다/);
  });

  it('승인 없음이 남으면 그 행을 알려 준다', () => {
    assertProblems(
      rows('| `A.kt` 정리 | 승인 없음 | 동작이 바뀜 |', '| b | 보강 | |'),
      /`A\.kt` 정리.*승인 없음/
    );
  });

  it('판정이 비었거나 정한 이름이 아니면 실패한다', () => {
    assertProblems(
      rows('| a |  | 이유 |', '| b | 괜찮음 | 이유 |', '| c | 필수 아님 | 이유 |'),
      /"a".*판정/,
      /"b".*판정/,
      /"c".*판정/
    );
  });

  it('승인됨에 대화 시각이 없거나 필수에 이유가 없으면 실패한다', () => {
    assertProblems(
      rows(
        '| a | 승인됨 | 사용자 결정 |',
        '| b | 승인됨 | 14:20 |',
        '| c | 필수 |  |',
        '| d | 필수 |'
      ),
      /"a".*시각/,
      /"b".*시각/,
      /"c".*이유/,
      /"d".*이유/
    );
  });

  it('덧붙인 제목("## 계획 대비 구현 (BE)")과 여러 절·여러 표를 모두 본다', () => {
    const body = `${rows('| a | 보강 | |').replace('## 계획 대비 구현', '## 계획 대비 구현 (BE)')}
## 계획 대비 구현 (문서)

${HEADER}
| b | 승인 없음 | |

${HEADER}
| c | 승인 없음 | |
`;

    assertProblems(body, /"b"/, /"c"/);
  });
});
