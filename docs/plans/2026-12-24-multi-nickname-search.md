# 닉네임을 여러 개 넣어도 검색되게 하기 (`#철수 #영희`)

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #347 · FE #888 · 2026-12-24 대조 · 이탈 1 · 미구현 0 — 판정 근거(파일:줄)는 각 PR 본문 "계획 대비 구현"

- 이탈(사용자 승인): FE 생성 스펙을 운영에서 전부 다시 받지 않고 게시글 목록 조회의 설명 한 줄만 바꿨다. 나머지 차이(관리자 API)는 FE #887이 담고 있어, 어느 쪽이 먼저 병합돼도 충돌하지 않게 했다
- 운영 확인(2026-12-24 배포 뒤): 글이 4개인 회원과 21개인 회원을 함께 찾으면 0개에서 25개로 바뀌었고, 두 회원의 글을 합친 것과 같았다. `nickname`과 `author`를 섞어도 같았다
- 계획에 없던 변경(보강): 문서 동기화 — `docs/PAGINATION.md`·`docs/OG-THUMBNAIL.md`의 줄 번호, 옛 계획 `2026-12-22-post-author-filter.md`(BE·FE 사본) 결과 블록의 "대체됨" 줄

<!-- plan-result:end -->

> `#닉네임`을 둘 이상 넣으면 0건이 나오는 문제를 고친다. `#`은 각자 자기 방식(부분 일치 또는 완전 일치)으로 사람을 찾고, 찾은 사람을
> 모두 합친다. BE PR 하나로 고치고, 배포한 뒤 FE PR 하나로 문서·주석·생성 스펙을 맞춘다.

## Context

검색창에 `#철수 #영희`를 치면 결과가 0건이다. FE는 `nickname=철수,영희`로 이어 보내는데(`search-parser.ts`의 `parseSearchQuery`), BE
`PostService.resolveAuthorFilter`가 이 값을 나누지 않고 닉네임에 "철수,영희"가 든 회원을 찾기 때문이다. 문서 감사 때 찾았고
FE `docs/SEARCH.md` §11에 알려진 문제로 적혀 있다.

같은 검색창의 다른 조건은 이미 합쳐진다. `@개발 @디자인`은 둘 중 하나라도 맞는 글을, `#"철수" #"영희"`(따옴표, 완전 일치)는 두 사람의
글을 돌려준다. 섞어 쓴 `#철수 #"영희"`는 지금 두 조건에 모두 맞는 회원만 찾아 역시 0건이다.

회원이 DevKim, kimchi, lee일 때 바뀌는 결과:

| 검색어 | 지금 | 고친 뒤 |
| --- | --- | --- |
| `#kim` | DevKim, kimchi | 그대로 |
| `#kim #lee` | 0건 | DevKim, kimchi, lee |
| `#dev #kim` | 0건 | DevKim, kimchi |
| `#"DevKim" #"lee"` | DevKim, lee | 그대로 |
| `#kim #"lee"` | 0건 | DevKim, kimchi, lee |
| `#kim #"kimchi"` | kimchi | DevKim, kimchi |

```mermaid
flowchart LR
  Q["검색창<br/>#kim #철수 #quot;lee#quot;"] --> N["nickname=kim,철수<br/>(부분 일치)"]
  Q --> A["author=lee<br/>(완전 일치)"]
  N -->|"쉼표로 나눠 앞 10개"| P["이름마다<br/>findIdsByNicknameContaining"]
  A -->|"쉼표로 나눔"| E["한 번에<br/>findIdsByNicknameIn"]
  P --> U["찾은 회원을 모두 합침"]
  E --> U
  U --> L["그 회원들의 글"]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

| 항목 | 결정 | 정한 쪽 | 근거·기각한 대안 |
| --- | --- | --- | --- |
| 여러 이름을 읽는 법 | 부분 일치든 완전 일치든 찾은 회원을 모두 합친다 | 사용자(대화 12-24) | "둘 다 만족"은 `#kim #lee`가 0건이 되고, `#dev #kim`처럼 한 사람을 좁히는 검색은 `#devkim`으로 할 수 있다. 업계는 `OR`을 직접 쓰는 방식([GitHub](https://docs.github.com/en/issues/tracking-your-work-with-issues/using-issues/filtering-and-searching-issues-and-pull-requests))과 같은 종류끼리 합치는 방식([Luigi's Box](https://docs.luigisbox.com/search/guides/filters-and-facets.md))으로 나뉜다. 우리 검색창에는 `OR`이 없고 `@카테고리`가 이미 뒤쪽이다 |
| 섞어 쓴 `#kim #"kimchi"` | 합친다(교집합을 없앤다) | 사용자(대화 12-24) | 교집합의 결과는 `#"kimchi"`만 쳤을 때와 같거나 0건이라 얻는 것이 없다. 단점: `#kim` 뒤에 따옴표 이름을 덧붙여도 결과가 줄지 않는다 |
| 부분 일치 이름의 개수 | 앞 10개까지. 11번째부터는 안내 없이 무시한다 | 사용자(대화 12-24) | 이름마다 DB를 한 번씩 조회하고 로그인 없이 부를 수 있는 주소다. 검색 단어의 한도(`PostSearchQuery.MAX_TOKENS`)와 같다. 완전 일치는 여러 개여도 조회가 한 번이라 한도를 두지 않는다 |
| 나누는 자리 | `PostService.resolveAuthorFilter` 안 | Claude | 카테고리와 `author`도 `PostService`에서 나눈다. `MemberService.findIdsByNicknameContaining`은 관리자 글 찾기(`PostAdminService`)도 쓰므로 고치지 않고 그대로 부른다. 새 함수와 새 쿼리는 만들지 않는다 |
| 이름의 앞뒤 공백, 쉼표만 온 값 | 공백은 떼고, 빈 값만 남으면 거르지 않는다 | Claude | `category`·`author`와 같은 규칙이다. `#,`만 치면 지금은 0건이고 앞으로는 전체 글이 나온다(`@,`와 같다) |
| "새로운 기능" 화면 | 올리지 않는다 | Claude | 드물게 쓰는 검색을 바로잡는 것이라 새로 알릴 기능은 아니다 |

## 세부 계획

### Phase 1. BE PR

| 위치 | 변경 내용 |
| --- | --- |
| `src/main/kotlin/com/example/linksphere/domain/post/PostService.kt` | `resolveAuthorFilter`에서 `nickname`도 `author`처럼 쉼표로 나누고, 앞 10개를 `findIdsByNicknameContaining`으로 하나씩 찾는다. `author`로 찾은 회원과 합집합을 돌려준다. 둘 다 비었으면 지금처럼 `null`(거르지 않음), 맞는 회원이 없으면 빈 집합(결과 없음). 상수 `MAX_NICKNAME_KEYWORDS = 10`과 이유 주석, 함수 설명 갱신 |
| `src/main/kotlin/com/example/linksphere/domain/post/PostController.kt` | API 설명에 `nickname`도 쉼표로 여러 개(앞 10개)이고, `nickname`과 `author`를 함께 보내면 합친다고 적는다. 요청·응답 모양은 그대로다 |
| `src/test/.../post/PostAuthorFilterIntegrationTest.kt` | 새 테스트: 부분 일치 두 개면 그 회원들의 글이 모두 나온다, 공백·빈 값이 섞여도 된다, 쉼표만 오면 거르지 않는다. **기존 단언 변경 1개**: "닉네임 필터와 작성자 필터를 함께 주면 둘 다 맞는 회원의 글만" → 합친 결과(요구가 바뀜) |
| `src/test/.../post/PostServiceTest.kt` | 새 테스트: 이름 11개를 주면 11번째는 찾지 않는다 |
| `CHANGELOG.md` | `[Unreleased]` `Fixed`에 `post` 항목 |
| `docs/plans/2026-12-24-multi-nickname-search.md` (신규) | 이 계획의 사본과 구현 결과 블록 |

### Phase 2. FE PR (BE 배포 확인 뒤)

| 위치 | 변경 내용 |
| --- | --- |
| `docs/SEARCH.md` §5 표기 표와 그 아래 문단 | `#닉네임` 여러 개는 "그중 누구의 글이든(앞 10개)", 두 표기를 섞으면 합친다고 고친다. 정한 이유를 한 문단으로 더한다 |
| `docs/SEARCH.md` §11 | "닉네임을 2개 이상 지정하면 0건" 항목을 지운다. "마지막 검토" 줄 갱신 |
| `src/widgets/post/post-list/utils/search-parser.ts` | "알려진 백엔드 버그" 주석을 지금 동작으로 고친다. 코드는 그대로 |
| `src/shared/api/generated/openapi.json`·`openapi.gen.ts` | API 설명이 바뀌므로 `pnpm codegen:fetch && pnpm codegen`으로 다시 만든다. 다른 세션의 스펙 갱신 PR #887과 겹치면 그 뒤에 rebase한다 |

FE 앱의 동작과 화면 코드는 바뀌지 않아 FE `CHANGELOG.md`에는 적지 않는다.

## 영향 범위

- **사용자:** 위 표의 검색 결과만 달라진다. 이름을 하나만 쓰거나 카드에서 작성자 이름을 누르는 검색은 그대로다.
- **배포 순서:** BE만 배포해도 바로 고쳐진다. 요청·응답 모양이 같아 옛 FE와도 맞는다. FE PR은 문서와 생성물뿐이다.
- **DB:** 구조 변경 없음. 이름 하나면 조회 수가 지금과 같고, 최대 10번까지 는다.
- **그대로인 것:** 탈퇴 신청 중인 회원 제외, 봇 숨기기, 쪽 넘기기, 관리자 글 찾기.
- **깨질 수 있는 것:** 맞는 회원이 없을 때 `null`을 돌려주면 전체 글이 나온다. 기존 테스트 "맞는 회원이 없으면 빈 작성자 집합"이 막는다.

## 검증 방법

완료 조건은 운영에서 여러 이름 검색이 각 이름 결과를 합친 것과 같고, 이름 하나 검색은 그대로인 것이다.

1. 새 통합 테스트를 먼저 써서 고치기 전에 0건으로 실패하는 출력을 남긴 뒤 고친다
2. BE: `./gradlew ktlintCheck`, 관련 테스트(`PostAuthorFilterIntegrationTest`, `PostServiceTest`, `QueryCountBaselineIntegrationTest`), `./gradlew openApiSpec`
3. `plan-verifier` 대조 → PR → CI 필수 체크 확인 → **병합 승인을 따로 받는다**
4. BE 배포 success를 확인한 뒤 운영 `GET /api/post`를 `nickname` 하나, 둘, `nickname`+`author`로 불러 결과를 비교한다(읽기 요청 몇 번). 실제 회원 닉네임은 PR과 문서에 적지 않는다
5. FE: `pnpm type-check`, `pnpm test:related`, `pnpm check:docs` → PR → CI → 병합 승인 → 배포 확인 → 두 저장소의 워크트리 정리

## 남은 것

없음
