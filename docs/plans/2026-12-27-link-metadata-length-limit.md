# 링크에서 가져온 제목·설명·그림 주소에 길이 상한을 둠 (BE)

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #357 · FE #894 · 2026-12-27 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): YouTube API의 긴 제목을 확인하는 테스트를 `SafeConnectTest` 대신 `UrlMetadataExtractorTest`에 둠. 로컬 서버가 필요 없는 테스트라서다
- 계획에 없던 변경(보강): 문서 동기화 — `README.md`의 파일 목록, `docs/AI-ASYNC-PROCESSING.md`·`docs/OG-THUMBNAIL.md`의 줄 번호
- 계획에 적지 못한 점: 이 상한은 FE `docs/DECISIONS.md` 2026-08-04의 "크롤링한 제목에 상한을 두지 않는다"를 뒤집는다. 승인 뒤에 찾아 사용자에게 알리고, FE #894에 새 결정 항목을 더함

<!-- plan-result:end -->

> 외부 페이지에서 읽은 값을 자르지 않고 저장하고 있어, 제목 300자·설명 1,000자·그림 주소 2,048자 상한을 둔다. BE PR 1개, DB·API 모양은 그대로다.

## Context

OWASP 점검(2026-12-27)에서 나온 다섯 항목 중 첫째다. 사용자가 "하나씩 시작"이라고 해서 이 계획은 첫째만 다룬다.

- 링크를 등록하면 `UrlMetadataExtractor.extract`가 페이지의 `og:title`·`og:description`·`og:image`를 읽어 저장한다. 본문은 5,000자,
  페이지는 4MB 상한이 있지만 이 세 값에는 상한이 없다. DB 칸도 모두 `text`다.
- 목록 API는 글을 한 번에 최대 50개(`Paging.MAX_PAGE_SIZE`) 내려주므로, 비정상적으로 긴 값이 섞이면 목록 응답이 Lambda 응답 상한
  6MB에 가까워진다([Lambda quotas](https://docs.aws.amazon.com/lambda/latest/dg/gettingstarted-limits.html)).
- 지금 피해는 없다. 운영 글 503개의 가장 긴 값은 제목 230자, 설명 912자, 그림 주소 863자다(2026-12-27 읽기 전용 조회).
  댓글 링크 카드 178개도 제목 168자, 설명 186자가 가장 길다.

```mermaid
flowchart LR
  P[외부 페이지] --> X["extract()"]
  Y[YouTube API] --> X
  X --> L{{"상한 적용 (신규)"}}
  L --> A[글 등록·수정]
  L --> B[작성 중 미리보기]
  L --> C[댓글 링크 카드]
  R[RSS 피드] --> F["FeedParser: 제목 상한 (신규)"] --> A
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (질문 카드 2026-12-27)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 상한 | 제목 300자, 설명 1,000자, 그림 주소 2,048자. 그림 주소가 넘으면 그림이 없는 글로 저장 | 지금 저장된 글이 모두 이 안에 든다. 기각: AI 결과와 같은 120자·500자(정상적인 긴 설명도 잘린다). 그림 주소는 자르면 깨지므로 버린다. 2,048은 `MemberDTO.kt`의 프로필 사진 주소와 같은 값 |
| 잘린 표시 | 끝에 `…`를 붙인다 | 상세 화면은 설명을 전부 보여 줘 문장이 끊긴 이유를 알 수 있어야 한다. 기각: 표시 없이 자르기 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 자르는 자리 | `extract()`의 결과 한 곳 | 글·미리보기·댓글이 모두 이 함수를 거친다. 기각: 저장하는 곳마다 자르기(빠뜨리기 쉽다), DB 제약(넘으면 등록이 실패한다) |
| 새 `object LinkPreviewLimits` | 상한 상수 셋과 자르는 함수 `truncate(text, maxLength)` 하나 | 여러 클래스가 쓰는 한도는 `…Limits` object에 둔다(`docs/BE-ARCHITECTURE.md` §7-12, 본뜬 파일 `PostMemoLimits.kt`). `truncate`·`ellips`·`isHighSurrogate`·`"…"`로 `src/main`을 찾았지만 자르는 함수는 없었다. 기존 `.take(n)`은 `…`를 붙이지 않고 이모지를 반으로 자를 수 있다. 비슷한 이름 확인: `LinkPreviewService`·`LinkPreviewRepository`와 같은 패키지의 한 가족 |
| 세는 방법 | `…`까지 합쳐 상한 이하. `String.length`로 세고, 이모지가 반으로 잘리면 그 반쪽도 버린다 | 상한은 크기를 막는 용도라 코드포인트로 셀 이유가 없다 |
| RSS 제목 | `FeedParser`가 읽는 제목에도 300자 상한 | 봇 글의 제목은 `extract()`를 거치지 않는다(`FeedItemProcessor.processFeedItem`이 `item.title`을 넘긴다) |
| 넣지 않는 것 | 사용자가 직접 쓴 제목, 유튜브 제목 새로 확인하기(`PostVideoRefreshService`) | 앞의 것은 WAF가 요청을 8KB로 막는다. 뒤의 것은 YouTube 공식 API에서만 온다 |
| 이미 저장된 글 | 고치지 않는다 | 상한을 넘는 글이 0개다 |
| "새로운 기능" 화면 | 올리지 않는다 | 사용자가 느낄 변화가 거의 없다 |

### 위험

- 1,000자가 넘는 정상 설명은 앞으로 잘린다. 지금까지 503개 중 0개였다. 상한을 늘려도 이미 잘린 글은 길어지지 않는다.
- 배포 전 10분 안에 캐시된 미리보기는 상한 없이 등록될 수 있다. 10분이 지나면 저절로 사라져 따로 막지 않는다.
- `feat/content-hide` 워크트리에서 다른 작업이 진행 중이다. 그쪽이 고친 파일과 겹치지 않는다. `CHANGELOG.md`는 겹칠 수 있어 병합 직전에 다시 본다.

## 세부 계획

모두 `link-sphere_BE_NEW`, `src/main/kotlin/com/example/linksphere/` 기준이다. 워크트리에서 작업한다.

| 위치 | 변경 내용 |
| --- | --- |
| `domain/linkpreview/LinkPreviewLimits.kt` (신규) | `MAX_TITLE_LENGTH = 300`, `MAX_DESCRIPTION_LENGTH = 1_000`, `MAX_IMAGE_URL_LENGTH = 2_048`과 이유 주석, `truncate` |
| `domain/linkpreview/UrlMetadataExtractor.kt:87` `extract` | 지금 본문을 private 함수로 옮기고, `extract`는 그 결과에 상한을 적용해 돌려준다. YouTube API로 끝나는 길과 oEmbed로 채운 제목도 포함된다 |
| `domain/feed/FeedParser.kt` `toRssEntry`·`toAtomEntry` | 제목에 `LinkPreviewLimits.truncate` 적용 |
| `src/test/…/linkpreview/SafeConnectTest.kt` | 아래 검증 1~4 |
| `src/test/…/feed/FeedParserTest.kt` | 아래 검증 5 |
| `docs/RSS-FEED-BOT.md` 설정값 표, `docs/BE-ARCHITECTURE.md` §7-12 | 상한 세 줄, `LinkPreviewLimits` 언급 |
| `CHANGELOG.md` | `[Unreleased]`의 `Fixed`에 항목 |
| `docs/plans/2026-12-27-link-metadata-length-limit.md` (신규) | 이 계획의 사본과 구현 결과 블록 |

FE 문서에 이 동작을 적은 곳이 있는지 구현 때 확인하고, 있으면 FE PR을 따로 연다.

## 영향 범위

- **바뀌는 것**: 앞으로 등록·수정·미리보기·댓글 링크 카드·봇 글에 저장되는 제목, 설명, 그림 주소. AI 분석에 넘기는 제목·설명도 같은 상한을 받는다.
- **바뀌지 않는 것**: API 응답의 모양, DB 구조, 저장된 글, 크롤링 실패 때 주소 앞 100자를 제목으로 쓰는 규칙, 본문 5,000자 상한.
- **배포**: 마이그레이션이 없어 BE만 배포하면 된다. 되돌릴 때는 PR을 되돌리면 된다.

## 검증 방법

실패하는 테스트를 먼저 쓰고, 고치기 전의 실패 출력을 PR에 남긴다. 테스트는 로컬 HTTP 서버에 붙어 `extract()`를 실제로 부른다.

1. 제목·설명이 상한을 넘으면 300자·1,000자로 줄고 `…`로 끝난다. 상한과 같은 길이면 그대로다.
2. 그림 주소가 2,048자를 넘으면 `null`이고 제목과 설명은 남는다.
3. YouTube API로 받은 긴 제목도 줄어든다.
4. 자르는 자리에 이모지가 걸려도 깨진 글자가 남지 않는다.
5. RSS와 Atom의 긴 제목이 300자로 줄어든다.
6. 상한 적용을 일부러 지워 1~5가 실패하는지 확인하고 되돌린다.
7. `./gradlew check`와 PR CI가 통과한다.
8. 배포 뒤 배포 워크플로 성공, 운영 목록 API 200, 읽기 전용 조회로 상한을 넘는 글 0개를 확인한다. 긴 페이지를 운영에 등록해 보지는 않는다.

**완료 조건**: 1~8이 증거와 함께 확인되고, 기존 테스트의 기대값을 바꾸지 않는다.

**순서**: 구현 → 새 검토자(`plan-verifier`)의 대조 → PR → CI 통과 → **사용자 병합 승인** → 배포 확인 → 워크트리 정리.

## 남은 것

- 2번(느린 사이트가 미리보기를 오래 붙잡는 문제)은 이 PR이 배포된 뒤 따로 계획한다.
- 3~5번과 심각도 "하" 항목은 그 뒤에 하나씩 계획한다.
