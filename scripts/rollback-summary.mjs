// `node scripts/rollback-summary.mjs` - deploy.yml deploy job의 맨 끝에서 돈다.
//
// 방금 배포를 되돌릴 때 쓸 직전 버전과 명령을 Actions 실행 화면(Summary)에 남긴다. 되돌리기는 사람이 CloudShell에서 한다.
import fs from 'node:fs';
import { rollbackSummaryOf } from './lib/rollback-summary.mjs';

const { AWS_REGION, FUNCTION_NAME, PREVIOUS, VERSION, GITHUB_STEP_SUMMARY } = process.env;

const summary = rollbackSummaryOf({
  functionName: FUNCTION_NAME,
  region: AWS_REGION,
  previous: PREVIOUS,
  current: VERSION,
});

console.log(summary);

if (GITHUB_STEP_SUMMARY) {
  fs.appendFileSync(GITHUB_STEP_SUMMARY, summary);
}
