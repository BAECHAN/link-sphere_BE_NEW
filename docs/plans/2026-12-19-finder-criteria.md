# Finder로 떼는 기준을 정하고 내 댓글 목록을 옮기기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #280 · 2026-12-19 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): `CommentRepository`의 주석이 원글 제목을 묻는 곳을 `MyCommentFinder`로 가리키게 고침(대조에서 발견)
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md`·`docs/PAGINATION.md`의 "마지막 검토" 줄, "남은 것"의 링크 미리보기 항목을 지금 코드(`PostService.crawl` 한 곳)에 맞춤
- 계획에 없던 변경(보강): `docs/BE-ARCHITECTURE.md` §11에 Modulith 도구는 쓰지 않아도 다른 기능의 데이터를 id로만 가리키는 방향은 따른다고 적음

<!-- plan-result:end -->

> 기능끼리 JOIN하지 않고 서로 물어서 합치는 지금 방식을 유지한다. 그렇게 읽는 목록을 언제 `*Finder`로 떼는지 `docs/BE-ARCHITECTURE.md`에 적고, 기준에 맞는 내 댓글 목록을 `CommentService`에서 `MyCommentFinder`로 옮긴다. Spring Modulith 도구 도입은 보류로 바꾼다.

## Context

이름 규칙을 정한 작업(#277·#278)에서 "조회 코드를 언제 `*Finder`로 떼는가"를 정하지 않고 남겼다. 같은 방식으로 읽는 두 목록이 지금은 서로 다른 곳에 있다.

| 목록 | 읽는 방법 | 지금 위치 |
|---|---|---|
| 북마크 | 북마크 읽기 → 글 기능에 "볼 수 있는 글은?" 묻기 → 모자라면 다시 읽기 | `BookmarkedPostFinder` |
| 내 댓글 | 댓글 읽기 → 같은 질문 → 모자라면 다시 읽기 | `CommentService.getMyCommentsByCursor` 안 (파일 623줄) |
| 피드 | 글 조회 한 번으로 내용과 순서가 정해진다 | `PostService` |

```mermaid
flowchart LR
  C["CommentController"] --> S["CommentService<br/>cursor 풀기·응답 만들기"]
  S --> F["MyCommentFinder (신규)<br/>어떤 댓글이 어떤 순서로 나오나"]
  F -->|"댓글 읽기"| R["CommentRepository"]
  F -->|"볼 수 있는 글의 제목은?"| L["PostLookupService"]
  F -.->|"쪽이 덜 찼으면 다시"| F
```

**완료 조건**: 기준이 문서에 있고, 내 댓글을 읽는 반복문이 `MyCommentFinder`에 있다. 화면, API, DB, cursor 값, SQL 문 수는 바뀌지 않는다. 기존 테스트의 기대값은 하나도 고치지 않는다.

## 정하는 기준

**한 쪽을 채우려고 다른 기능에 묻고, 그 답에 맞춰 다시 읽거나 순서를 맞추는 목록이면 `*Finder`로 뗀다.**

- Finder가 하는 일: 어떤 항목이 어떤 순서로 나오는지, 다음 쪽이 있는지 정한다.
- Service에 남는 일: 권한 확인, cursor 문자열을 풀고 만들기, 응답 만들기, 트랜잭션.
- Finder로 떼지 않는 경우: 조회 한 번으로 내용과 순서가 정해지는 목록(피드). 읽은 뒤 이름이나 개수만 붙이는 목록(댓글 목록).

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 다른 기능의 데이터를 섞은 목록 | 지금처럼 JOIN 없이 물어서 합친다 | Modulith 문서의 "내부는 다른 모듈이 쓰지 않는다"와 Spring 팀의 "id로만 가리킨다"에 맞는다. JOIN 허용은 한 번 골랐다가 거뒀다 | 사용자 |
| 이벤트로 사본을 두는 방식 | 쓰지 않는다 | 사본이 늦게 바뀌는 동안 비공개로 바꾼 글이 남에게 보일 수 있다. 검색하려면 제목·설명·태그·AI 요약까지 복사해야 한다 | 사용자 |
| 내 댓글 목록 | `MyCommentFinder`로 옮긴다 | 그대로 두면 기준을 정하자마자 예외가 생긴다 | 사용자 |
| Spring Modulith 도구 | "3단계 도입 예정"에서 "보류"로 바꾼다 | 2026-11-15에 정한 이유는 학습이었다. 그때 본 문제(순환, 남의 테이블 직접 사용)는 우리 테스트가 막고 있다 | 사용자 |
| 기능 사이의 외래 키(FK) | 유지하고, Modulith 쪽 권고와 다르다고 적는다 | 글이 지워졌는데 북마크만 남는 일을 DB가 막는다. DB를 나눌 계획이 없다 | Claude(답변에서 추천, 이 승인으로 확정) |
| 두 Finder의 공통 코드 | 만들지 않는다 | 반복문 모양은 비슷하지만 내 댓글은 "마지막으로 읽은 댓글"을 cursor로 쓴다. 두 곳뿐이라 공통 틀이 더 복잡하다 | Claude |
| 옮기면서 정리 | 하지 않는다. 반복문을 그대로 옮긴다 | 이동과 로직 변경이 섞이면 동작이 같은지 검토하기 어렵다 | Claude |
| 기준을 막는 테스트 | 만들지 않고 리뷰로 본다 | "묻고 다시 읽는다"는 코드 모양을 기계로 가려내기 어렵다 | Claude |

### 공식 근거

- [Modulith Fundamentals](https://docs.spring.io/spring-modulith/reference/fundamentals.html): 내부 구현은 다른 모듈이 접근하지 않는 것이다.
- [Oliver Drotbohm의 답변](https://github.com/spring-projects/spring-modulith/discussions/1270#discussioncomment-14556868): 다른 묶음은 id로만 가리키고, JPA 연관관계는 모듈 사이에 두지 않는다.
- [FK에 대한 답변](https://github.com/spring-projects/spring-modulith/discussions/930): 기능 사이의 FK는 피하는 쪽을 권한다.
- 다른 모듈의 데이터를 섞은 목록을 읽는 방법을 정해 둔 공식 지침은 찾지 못했다. `*Finder`는 Spring의 규칙이 아니라 이 레포의 규칙이다.

## 세부 계획

PR 하나로 한다. 제목은 `refactor(comment)`다.

**코드** (`src/main/kotlin/com/example/linksphere/domain/`)

| 위치 | 변경 내용 |
|---|---|
| `comment/MyCommentFinder.kt` (신규, `@Component`) | `findAfter(userId, after, size): KeysetSlice<MyComment>`. `getMyCommentsByCursor`의 `while` 반복문, `readMyComments`, `MY_COMMENTS_REFILL_ROWS`와 설명 주석을 옮긴다. 모양은 `BookmarkedPostFinder`를 본뜬다 |
| 같은 파일 | `data class MyComment(comment, postTitle)` |
| `comment/CommentService.kt` `getMyCommentsByCursor` | cursor 풀기 → `myCommentFinder.findAfter` → `MyCommentResponse`로 바꾸기 → `nextKeys`로 cursor 만들기만 남긴다. 생성자에 `MyCommentFinder`를 더한다 |
| `interaction/BookmarkedPostFinder.kt` | 주석이 가리키는 상수 위치만 고친다 |

비슷한 이름 확인: `MyComment`는 `MyCommentResponse`·`MyCommentPageResponse`(화면에 보낼 모양)와 같은 가족이고, 응답으로 바꾸기 전의 값이다.

**테스트** (`src/test/kotlin/com/example/linksphere/`)

| 위치 | 변경 내용 |
|---|---|
| `domain/comment/CommentServiceTest.kt` | mock 저장소를 물린 실제 `MyCommentFinder`를 생성자에 넘긴다. 테스트 내용과 기대값은 그대로 둔다 |
| `CommentService`를 `@Import`하는 통합 테스트 11개 (`MyCommentIntegrationTest`, `QueryCountBaselineIntegrationTest` 등) | `@Import`에 `MyCommentFinder`만 더한다 |

**문서**

| 위치 | 변경 내용 |
|---|---|
| `docs/BE-ARCHITECTURE.md` §3 "역할 접미사" | `*Finder` 행에 위 기준과 예 `MyCommentFinder`를 적는다. 표 아래에 떼는 경우와 떼지 않는 경우를 짧게 더한다 |
| 같은 문서 §3 "다른 도메인 Repository·엔티티 직접 사용 금지" | JOIN 허용을 2026-12-19에 다시 검토했고 유지하기로 한 이유 |
| 같은 문서 §7-8 | `CommentService.getMyCommentsByCursor`를 `MyCommentFinder`로 |
| 같은 문서 §11 도구 표의 Modulith 행 | "보류"와 다시 검토할 조건(개발자가 늘 때, 기능을 따로 배포해야 할 때, 지금 테스트로 못 막는 얽힘이 생길 때). FK가 권고와 다른 점도 적는다 |
| 같은 문서 "남은 것" | "3단계에서 정리한다"고 적힌 항목을 보류에 맞게 고친다 |
| `docs/PAGINATION.md`, `README.md` 파일 트리, `.claude/CLAUDE.md` 패턴 표 | 바뀐 위치와 줄 번호, 새 파일, 기준 한 줄 |
| `docs/plans/2026-11-15-be-structure-stage1.md`, `2026-11-16-be-structure-stage2.md` | 구현 결과 블록에만 "대체됨: 3단계는 보류"를 덧붙인다. 원문은 고치지 않는다 |
| `docs/plans/2026-12-19-finder-criteria.md` (신규) | 이 계획 사본과 구현 결과 블록 |

`CHANGELOG.md`는 고치지 않는다. 동작이 그대로인 `refactor`다.

## 영향 범위

- **화면·API·DB·FE**: 바뀌지 않는다. 이미 받은 cursor도 그대로 쓸 수 있다.
- **배포**: `src/**`가 바뀌어 병합하면 운영에 배포된다. 순서를 맞출 다른 저장소는 없다.
- **깨질 수 있는 것**: `@Import`를 빠뜨린 통합 테스트는 빈을 찾지 못해 시작할 때 실패하므로 바로 드러난다. `MyCommentFinder`는 저장소와 `PostLookupService`만 참조해 순환이 생기지 않는다.

## 검증 방법

1. **동작이 같은지**: `CommentServiceTest`와 `MyCommentIntegrationTest`(가려진 댓글이 섞인 6가지 경우)가 기대값 변경 없이 통과한다.
2. **테스트가 실제로 잡는지**: `MyCommentFinder`의 다시 읽는 조건을 일부러 깨서 실패하는지 보고 되돌린다.
3. **문 수**: `QueryCountBaselineIntegrationTest`의 내 댓글 기준값 2가 그대로 통과한다.
4. **규칙**: `NamingRulesTest`, `ModuleBoundaryRulesTest`, `PackageGraphDocTest`가 통과한다.
5. **전체 검사**: PR CI와 같은 `./gradlew ktlintCheck test integrationTest shadowJar`.
6. **마무리**: `plan-verifier` 대조 → PR → CI → 사용자의 병합 확인 → 배포 성공 확인 → 운영 "내 댓글" 화면 확인 → 워크트리 정리. 운영 화면은 로그인이 필요해 사용자에게 한 번 열어 달라고 부탁한다.

## 남은 것

이번에 하지 않는 것:

- `BookmarkedPostFinder`의 많은 인자(9~10개)와 위치로 꺼내는 cursor 값.
- `FeedItemProcessor`·`PostResponseAssembler`만 `@Component`가 아닌 `@Service`인 것.
- main에서 부르는 곳이 없는 `FcmTokenService.findTokensByUserId`.
