// 새 버전을 공개하기 전에 로그인한 사용자의 요청을 보내 본다(scripts/verify-signed-in.mjs가 쓴다).
// AWS 호출과 분리해 두어 토큰·쿠키를 넘기는 순서와 판정을 단위 테스트로 고정한다(scripts/lib/verify-signed-in.test.mjs).
// 저장소가 공개라 배포 로그도 공개된다. 요청 이름, 상태 코드, 오류 code만 적고 응답 본문은 적지 않는다.

const REFRESH_COOKIE_NAME = '__Host-refreshToken';

// 로그인해야 읽히는 것만 읽는다. 공개 계정에 글이나 북마크가 쌓이지 않게 쓰는 요청은 넣지 않는다.
const READS = [
  { name: '북마크 폴더', path: '/api/bookmark/folders' },
  { name: '북마크한 글', path: '/api/bookmark/folders/all/posts', query: 'size=5' },
  { name: '알림', path: '/api/notifications', query: 'size=5' },
  { name: '알림 개수', path: '/api/notifications/summary' },
  { name: '내 댓글', path: '/api/comment/my', query: 'size=5' },
];

/** Lambda Function URL이 함수에 넘기는 모양 중 이 검사에 필요한 것만 담는다. */
function eventOf({ method = 'GET', path, query = '', headers = {}, cookies, body }) {
  return {
    rawPath: path,
    rawQueryString: query,
    headers,
    ...(cookies && { cookies }),
    ...(body && { body: JSON.stringify(body) }),
    requestContext: { http: { method } },
  };
}

function parseBody(response) {
  try {
    return JSON.parse(response.body);
  } catch {
    return undefined;
  }
}

function findRefreshToken(response) {
  const prefix = `${REFRESH_COOKIE_NAME}=`;
  const cookie = response.cookies?.find((value) => value.startsWith(prefix));

  return cookie?.slice(prefix.length).split(';')[0];
}

/**
 * 로그인하고, 로그인해야 읽히는 것을 읽고, 로그아웃한다. 중간에 실패해도 로그인이 남지 않게 로그아웃은 보낸다.
 *
 * @param {object} options
 * @param {(event: object) => { statusCode?: number, body?: string, cookies?: string[] }} options.invoke 새 버전을 부르는 함수
 * @param {string | undefined} options.email 로그인할 계정
 * @param {string | undefined} options.password 그 계정의 비밀번호
 * @param {(value: string) => void} options.mask 로그에서 가릴 값을 받는다
 * @param {(line: string) => void} options.log
 * @returns {string[]} 실패한 이유. 비어 있으면 통과다
 */
export function verifySignedIn({ invoke, email, password, mask, log }) {
  if (!email || !password) {
    return ['DEMO_EMAIL이나 DEMO_PASSWORD가 비어 있다 — 저장소 비밀값 DEMO_PASSWORD를 등록한다(docs/DEPLOY.md "GitHub 설정")'];
  }

  const failures = [];

  /** 부르고 상태 코드를 확인한다. 다르면 실패로 적고 undefined를 돌려준다. */
  function send(name, request, { status = 200, hint = '' } = {}) {
    let response;

    try {
      response = invoke(eventOf(request));
    } catch (error) {
      failures.push(`${name}: 부르지 못함(${error.message})`);

      return undefined;
    }

    log(`${name}: statusCode=${response.statusCode}`);

    if (response.statusCode !== status) {
      const code = parseBody(response)?.code ?? '';

      failures.push(`${name}: ${`${response.statusCode} ${code}`.trim()} (기대한 값 ${status})${hint}`);

      return undefined;
    }

    return response;
  }

  const login = send(
    '로그인',
    {
      method: 'POST',
      path: '/api/auth/login',
      headers: { 'content-type': 'application/json' },
      body: { email, password },
    },
    { hint: ' — 401이면 데모 비밀번호와 비밀값 DEMO_PASSWORD가 같은지 먼저 본다' }
  );

  if (!login) {
    return failures;
  }

  const accessToken = parseBody(login)?.data?.accessToken;
  const refreshToken = findRefreshToken(login);

  [accessToken, refreshToken].filter(Boolean).forEach(mask);

  // CloudFront가 Authorization을 덮어써서 FE도 이 헤더로 보낸다(SessionAuthenticationFilter)
  const headers = { 'x-access-token': accessToken };
  const readAccount = { path: '/api/auth/account', headers };

  if (accessToken) {
    const account = send('내 정보', readAccount);

    if (account && parseBody(account)?.data?.email !== email) {
      failures.push('내 정보: 로그인한 계정이 아니라 다른 회원의 정보가 왔다');
    }

    for (const { name, path, query } of READS) {
      send(name, { path, query, headers });
    }
  } else {
    failures.push('로그인: 응답에 accessToken이 없다');
  }

  if (!refreshToken) {
    failures.push('로그인: 응답에 refreshToken 쿠키가 없다');

    return failures;
  }

  const logout = send('로그아웃', {
    method: 'POST',
    path: '/api/auth/logout',
    cookies: [`${REFRESH_COOKIE_NAME}=${refreshToken}`],
  });

  if (logout && accessToken) {
    send('로그아웃한 뒤 내 정보', readAccount, { status: 401 });
  }

  return failures;
}
