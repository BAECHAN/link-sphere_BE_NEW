// 계획을 거친 PR의 본문에서 계획에 없던 변경마다 판정이 있고 승인 없는 것이 남지 않았는지 본다(scripts/check-pr-body.mjs가 쓴다).
// 판정이 사실과 맞는지는 보지 않는다 - 대조 에이전트와 병합을 승인하는 사람이 본다(docs/CI-CHECK-GATE.md §4.4).
// FE scripts/lib/pr-body.js의 `findUnplannedChangeProblems`와 같은 규칙·같은 안내 문구다. 규칙의 정본은 FE
// docs/PR-BODY-CHECK.md §5.3이고, 고칠 때는 두 저장소를 함께 고친다. FE의 필수 절 검사는 여기 없다(2026-12-19 사용자 결정).

const HEADING = /^(#{1,2}) (.+)$/;
const FENCE = /^\s*(```|~~~)/;
// 표 구분선·빈 목록(-, - [ ])처럼 글자 없이 기호만 있는 줄
const SYMBOLS_ONLY = /^[\s|:\-[\]]*$/;

const PLAN_SECTION = '계획 대비 구현';
const UNPLANNED = '계획에 없던 변경';
// "계획에 없던 변경: 없음". 굵게 쓰거나 불릿으로 써도 된다
const NO_UNPLANNED =
  /^(?:[-*]\s+)?(?:\*\*)?계획에 없던 변경(?:\*\*)?\s*[:：]\s*(?:\*\*)?\s*없음(?:\*\*)?\.?$/;
const APPROVED_AT = /대화\s+(?:\d{2}-\d{2}\s+)?\d{2}:\d{2}/;

function stripComments(text) {
  return text.replace(/<!--[\s\S]*?-->/g, '');
}

/**
 * `## 제목`별로 내용 줄을 모은다. 코드 블록 안의 `# `·`## `(셸 주석 등)는 제목으로 보지 않는다.
 * `# ` 제목도 절의 끝으로 본다.
 */
function collectSections(body) {
  const sections = [];
  let current = null;
  let inFence = false;

  for (const line of stripComments(body).split(/\r?\n/)) {
    if (FENCE.test(line)) {
      inFence = !inFence;
    }

    const heading = inFence ? null : HEADING.exec(line);

    if (heading) {
      current = heading[1] === '##' ? { title: heading[2].trim(), lines: [] } : null;

      if (current) {
        sections.push(current);
      }

      continue;
    }

    current?.lines.push(line);
  }

  return sections;
}

/** "## 계획 대비 구현 (BE)"처럼 이름 뒤에 덧붙인 제목도 그 절로 본다 */
function matchesName(title, name) {
  return title === name || title.startsWith(`${name} `) || title.startsWith(`${name}(`);
}

/** 표의 한 줄을 칸으로 나눈다. `\|`는 칸 안의 글자다 */
function splitCells(line) {
  return line
    .replace(/^\|/, '')
    .replace(/(?<!\\)\|$/, '')
    .split(/(?<!\\)\|/)
    .map((cell) => cell.trim());
}

/** 첫 칸이 "계획에 없던 변경"인 표들의 행과, "없음"이라고 적은 줄이 있는지. 코드 블록 안은 읽지 않는다 */
function readUnplannedChanges(lines) {
  const rows = [];
  let hasTable = false;
  let hasNone = false;
  let inFence = false;
  let inTable = false;

  for (const raw of lines) {
    const line = raw.trim();

    if (FENCE.test(line)) {
      inFence = !inFence;
    }

    if (inFence || !line.startsWith('|')) {
      inTable = false;
      hasNone ||= !inFence && NO_UNPLANNED.test(line);
      continue;
    }

    const cells = splitCells(line);

    if (!inTable) {
      inTable = cells[0].replaceAll('*', '') === UNPLANNED;
      hasTable ||= inTable;
      continue;
    }

    if (!SYMBOLS_ONLY.test(line)) {
      rows.push(cells);
    }
  }

  return { rows, hasTable, hasNone };
}

/** 행 하나의 문제. 없으면 null */
function findRowProblem([change, rawVerdict = '', reason = '']) {
  const verdict = rawVerdict.replaceAll('*', '').trim();

  switch (verdict) {
    case '보강':
      return null;
    case '필수':
      return reason ? null : `"${change}": 필수인 이유가 없습니다`;
    case '승인됨':
      return APPROVED_AT.test(reason)
        ? null
        : `"${change}": 승인받은 시각이 없습니다 — "대화 MM-DD HH:MM"으로 적습니다`;
    case '승인 없음':
      return `"${change}": 승인 없음이 남아 있습니다 — 승인받거나, 분리하거나, 되돌린 뒤 행을 고칩니다`;
    default:
      return `"${change}": 판정이 없거나 정한 이름이 아닙니다 — 필수·보강·승인됨·승인 없음 중 하나를 적습니다`;
  }
}

/**
 * 계획을 거친 PR("## 계획 대비 구현" 절이 있는 본문)에서 계획에 없던 변경의 판정 문제를 하나씩 돌려준다.
 * 절이 없으면 보지 않는다. 빈 배열이면 통과다.
 *
 * @param {string | null | undefined} body PR 본문
 * @returns {string[]}
 */
export function findUnplannedChangeProblems(body) {
  const sections = collectSections(body ?? '').filter(({ title }) =>
    matchesName(title, PLAN_SECTION)
  );

  if (sections.length === 0) {
    return [];
  }

  const found = sections.map(({ lines }) => readUnplannedChanges(lines));
  const rows = found.flatMap((section) => section.rows);

  if (rows.length > 0) {
    return rows.map(findRowProblem).filter((problem) => problem !== null);
  }

  if (found.some(({ hasNone }) => hasNone)) {
    return [];
  }

  const hint = `없으면 "${UNPLANNED}: 없음" 한 줄을 적습니다`;

  return found.some(({ hasTable }) => hasTable)
    ? [`"${UNPLANNED}" 표에 행이 없습니다 — ${hint}`]
    : [`"## ${PLAN_SECTION}"에 "${UNPLANNED}" 표가 없습니다 — ${hint}`];
}
