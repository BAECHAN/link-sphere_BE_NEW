// 배포가 끝났을 때 Actions 실행 화면에 보여 줄 되돌리기 안내를 만든다(scripts/rollback-summary.mjs가 쓴다).
// AWS 호출·파일 쓰기와 분리해 두어 문구와 명령을 단위 테스트로 고정한다(scripts/lib/rollback-summary.test.mjs).
// 저장소가 공개라 이 글도 공개된다. 버전 번호와 문서에 이미 있는 이름만 담는다.

/**
 * @param {object} deployment
 * @param {string} deployment.functionName Lambda 함수 이름
 * @param {string} deployment.region 함수가 있는 리전
 * @param {string | undefined} deployment.previous 승격하기 전에 prod가 가리키던 버전. 읽지 못했으면 빈 값
 * @param {string} deployment.current 이번에 승격한 버전
 * @returns {string} GitHub 마크다운
 */
export function rollbackSummaryOf({ functionName, region, previous, current }) {
  const title = '## 되돌리기\n';

  if (!/^\d+$/.test(previous ?? '')) {
    return `${title}
- 새 버전: ${current}
- 직전 버전을 읽지 못했다. \`docs/LAMBDA-CONFIG-ROLLBACK.md\` "현재 기준 안전한 롤백 지점 찾는 법"으로 찾는다.
`;
  }

  if (previous === current) {
    return `${title}
- 배포하기 전에도 이미 ${current}였다. 바뀐 것이 없어 이번 배포로 되돌릴 곳이 없다. 그 앞의 배포 실행 화면을 본다.
`;
  }

  return `${title}
- 새 버전: ${current}
- 직전 버전: ${previous}

### 먼저 볼 것

하나라도 해당하면 아래 명령을 실행하지 않고 문서부터 본다.

- **DB 구조를 바꾼 배포인가**: 이 실행에서 \`migrate\` 작업이 돌았으면 옛 코드가 새 구조에서도 도는지 확인한다(\`docs/DEPLOY.md\` 16장).
- **숨긴 글이나 댓글이 있는가**: 숨기기를 모르는 버전으로 되돌리면 숨긴 것이 모두에게 보인다(\`docs/CONTENT-MODERATION.md\` 7장).
- **FE를 먼저 되돌려야 하는가**: 화면이 새 API에 기대고 있으면 BE만 되돌릴 때 깨진다(\`docs/DEPLOY.md\` "수동 개입이 필요한 경우").

### 명령

CloudShell에서 실행한다. 1번에서 200이 다섯 번 나올 때만 2번으로 간다.

1. 직전 버전이 지금도 도는지 확인한다.

\`\`\`bash
export AWS_REGION=${region}
echo '{"rawPath":"/api/post","rawQueryString":"size=5","requestContext":{"http":{"method":"GET"}}}' > /tmp/event.json

for i in 1 2 3 4 5; do
  aws lambda invoke --function-name ${functionName}:${previous} --payload fileb:///tmp/event.json /tmp/out.json > /dev/null && jq -r '.statusCode' /tmp/out.json
done
\`\`\`

\`SnapStartNotReadyException\`이 나오면 오래 쓰지 않아 스냅샷이 지워진 것이다. 아래 명령이 끝나기를 기다렸다가 1번을 다시 한다.

\`\`\`bash
aws lambda wait published-version-active --function-name ${functionName} --qualifier ${previous}
\`\`\`

2. \`prod\`를 직전 버전으로 옮긴다. 마지막 줄이 ${previous}이면 끝이다.

\`\`\`bash
aws lambda update-alias --function-name ${functionName} --name prod --function-version ${previous} > /dev/null
aws lambda get-alias --function-name ${functionName} --name prod --query 'FunctionVersion' --output text
\`\`\`

### 되돌린 뒤

- 몇 시간 안에 \`deploy-drift\` 이슈가 열려 새 버전으로 승격하라고 한다. 일부러 되돌린 것이니 따르지 않는다.
- main에 다음 배포가 돌면 \`prod\`가 다시 새 버전으로 올라간다. 문제를 고치거나 되돌린 코드를 먼저 병합한다.
`;
}
