// `node scripts/check-pr-body.mjs [본문 파일]`
//
// pr-body.yml이 PR이 열리거나 본문이 바뀌거나 커밋이 올라올 때 PR_BODY 환경변수로 본문을 넘겨 실행한다.
// 로컬에서는 `gh pr create --body-file`에 넘길 파일을 인자로 주면 PR을 열기 전에 같은 검사를 한다.
// 판정 규칙은 lib/unplanned-changes.mjs, 배경은 docs/CI-CHECK-GATE.md §4.4.
import fs from 'node:fs';
import { findUnplannedChangeProblems } from './lib/unplanned-changes.mjs';

const bodyFile = process.argv[2];
const body = bodyFile ? fs.readFileSync(bodyFile, 'utf8') : process.env.PR_BODY;

// 본문이 빈 PR은 PR_BODY가 빈 글자로 온다. 아예 없으면 파일 인자를 빠뜨린 것이라, 검사한 것처럼 통과시키지 않는다
if (body === undefined) {
  console.error('검사할 본문이 없다. 사용법: node scripts/check-pr-body.mjs <본문 파일>');
  process.exit(2);
}

const problems = findUnplannedChangeProblems(body);

if (problems.length === 0) {
  console.log('PR 본문 확인 통과');
  process.exit(0);
}

for (const problem of problems) {
  // GitHub Actions에서는 ::error::가 PR 체크 화면에 주석으로 뜬다
  console.log(process.env.GITHUB_ACTIONS ? `::error::${problem}` : `- ${problem}`);
}

console.log(
  '\n본문을 고치면 이 검사가 다시 돈다. 표를 채우는 법은 .github/pull_request_template.md, 이유는 docs/CI-CHECK-GATE.md §4.4'
);
process.exit(1);
