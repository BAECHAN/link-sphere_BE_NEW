# 하나짜리·여러 개짜리 함수 이름을 맞추고 테스트로 막음

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #292 · 2026-12-20 대조 · 이탈 1 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(절차): 계획의 흐름 그림은 워크트리를 만든 직후 계획 사본을 먼저 커밋하고 검사를 넣는 순서였는데, 실제로는 사본을 커밋하지 않은 채 검사·이름 변경·문서를 먼저 하고 끝에 한 커밋으로 묶음 — 계획 "절차"의 "커밋은 하나"에 맞춤
- 계획에 없던 변경(보강): `docs/BE-ARCHITECTURE.md` §3에 "짝이 없는 여러 개짜리 함수는 복수형 이름을 그대로 쓴다" 한 줄 — 계획의 "범위 밖" 결정을 규칙 문장으로 옮김
- 계획에 없던 변경(보강): `NamingRulesTest` 클래스 주석에 새 검사와 못 막는 짝(첫 낱말까지 다른 짝)을 적음
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md`·`docs/ACCOUNT-DELETION.md`의 "마지막 검토" 줄
- 대조 뒤 보완함: 이름을 기계적으로 바꿔 어색해진 테스트 이름 두 개의 조사를 맞춤(`findProfileMap는` → `findProfileMap은`)
- 참고: 판단 표의 "기존 테스트 7개"는 실제로 8개다. 새 테스트까지 9개다
- 참고: 판단 표의 "여러 개짜리 함수의 이름 — 사용자"는 `List`만 사용자가 골랐고, `Map`·`All`과 "끝에 돌려주는 모양을 적는다"는 Claude 제안을 사용자가 승인한 것이다
- 대체됨: `docs/plans/2026-12-21-plural-naming.md`(#308) — 사용자 결정으로 여러 개짜리 함수 끝의 `List`·`Map`을 복수형으로 되돌리고(`toResponses`, `countByPostIds`, `findSummaries`, `findProfiles`) `s` 짝을 막던 검사를 지움. `to…`·`from` 규칙과 `toResponse`, `…All` 이름은 그대로다

<!-- plan-result:end -->

> BE 함수 5개의 이름을 바꾸고(동작은 그대로), 규칙을 `docs/BE-ARCHITECTURE.md` §3에 적고, 같은 모양이 다시 생기지 않게
> `NamingRulesTest`에 검사 하나를 더한다. 저장소는 BE(`link-sphere_BE_NEW`) 하나, PR 하나다.

## Context

BE 이름 규칙을 하나씩 점검하던 중(2026-12-20 대화) 두 가지가 규칙 없이 갈려 있는 것을 찾았다.

- **응답으로 바꾸는 함수의 이름이 갈려 있다.** `PostResponseAssembler`는 `convertToResponse`(글 하나)와
  `buildResponsesFromPosts`(글 목록)를 쓰고, `CommentService`는 `to…`를 쓴다.
- **하나짜리와 여러 개짜리 함수가 `s` 한 글자로만 갈린 곳이 있다.** 사용자가 "헷갈리고, 나중에 이 모양을 보고 또 `s`만 붙이게
  된다"고 짚었다.

지금 코드의 "하나 / 여러 개" 짝은 다섯 쌍이다(같은 파일 안의 짝을 스크립트로 측정).

| 하나짜리 | 여러 개짜리 | 구분 | 여러 개짜리가 돌려주는 것 |
|---|---|---|---|
| `countByPostId` | `countByPostIds` | `s` 하나 | `Map<글 id, 댓글 수>` |
| `getSummary` | `findSummaries` | 첫 낱말 + `s` | `Map<글 id, 요약>` |
| `getProfile` | `findProfiles` | 첫 낱말 + `s` | `Map<회원 id, 프로필>` |
| `requireVisible` | `requireAllVisible` | `All` | 없음 |
| `requireCanAdd` | `requireCanAddAll` | `All` | 없음 |

**사전 조사** — 업계에 정답은 하나가 아니고 네 방식이 모두 쓰인다(조회 에이전트가 읽은 것, 재인용).

- 끝에 `s`: [MapStruct 공식 예제](https://raw.githubusercontent.com/mapstruct/mapstruct/main/documentation/src/main/asciidoc/chapter-6-mapping-collections.asciidoc)의 `carToCarDto` / `carsToCarDtos`
- `List`·`Collection`: [Spring HATEOAS `RepresentationModelAssembler`](https://docs.spring.io/spring-hateoas/docs/current/api/org/springframework/hateoas/server/RepresentationModelAssembler.html)의 `toModel` / `toCollectionModel`
- `All`: [Spring Data `CrudRepository`](https://docs.spring.io/spring-data/commons/docs/current/api/org/springframework/data/repository/CrudRepository.html)의 `findById` / `findAllById`
- 같은 이름: [JHipster 샘플 `EntityMapper`](https://raw.githubusercontent.com/jhipster/jhipster-sample-app-dto/main/src/main/java/io/github/jhipster/sample/service/mapper/EntityMapper.java)의 `toDto(하나)` / `toDto(목록)`
- 이름 끝에 돌려주는 모양을 적는 선례는 설치된 jar에서 직접 확인했다: kotlin-stdlib 2.4.21의 `toList`·`toSet`·`toMap`,
  spring-jdbc 7.1.1 `JdbcOperations`의 `queryForList`·`queryForMap`·`queryForObject`.

```mermaid
flowchart TD
    A[워크트리 생성 · 계획 사본 커밋] --> B[검사만 먼저 추가]
    B --> C{NamingRulesTest 실패하나}
    C -- "countByPostId / countByPostIds 두 클래스만" --> D[함수 5개 이름 변경]
    C -- "다른 짝도 나옴" --> X[멈추고 사용자에게 보고]
    D --> E[문서 반영]
    E --> F[ktlintCheck · test · 옛 이름 0건 확인]
    F --> G[plan-verifier 대조 → PR → CI]
    G --> H[사용자 병합 승인 → 배포 확인 → 워크트리 정리]
```

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 응답으로 바꾸는 함수의 첫 낱말 | `to…`(결과 타입 쪽에 두면 `from`) | Java 날짜 API 이름 규칙의 `to`·`from`([Oracle](https://docs.oracle.com/javase/tutorial/datetime/overview/naming.html)), Spring Assembler의 `toModel`. 기각: `build…` — 업계에서는 빌더의 마지막 단계를 뜻하고 우리 코드에도 `.build()`가 39곳 있어 뜻이 둘이 된다 | 사용자 |
| 여러 개짜리 함수의 이름 | 끝에 돌려주는 모양을 적는다 — 목록 `List`, 표 `Map`, 돌려주는 것 없음 `All` | 기각: `s`(한 글자 차이라 헷갈린다는 사용자 우려), 같은 이름(목록용은 인자와 조회 방식이 달라 차이가 가려짐) | 사용자 |
| 이미 있는 짝 | `s`로 가른 세 쌍도 함께 바꾼다. `All`로 가른 두 쌍은 그대로 | 방식이 둘로 남으면 다음 코드가 어느 쪽을 따라 할지 정해지지 않는다 | 사용자 |
| `countByPostIds`의 새 이름 | `countMapByPostId` | 기각: `countByPostIdIn` — 바로 아래 저장소 함수(`CommentRepository.countByPostIdIn`)와 이름이 같아진다. `countMap` — 무엇으로 찾는지 빠진다 | Claude 제안, 사용자 승인 |
| 검사 범위 | 같은 클래스에서 함수 이름이 `s` 하나만 다르면 실패 | 기각: 첫 낱말 `get`·`find`를 떼고 비교하는 넓은 검사 — `y→ies`까지 다뤄야 해 판정이 길어지고, 첫 낱말이 다르면 한눈에 구분된다 | 사용자 승인 범위 그대로 |
| 새로 만드는 것: 테스트 함수 1개 | `NamingRulesTest`에 `하나짜리와 여러 개짜리 함수를 s만으로 가르지 않는다` 추가 | 기존 테스트 7개(`NamingRulesTest.kt:73-134`)는 함수 하나의 이름과 반환형만 보고, 함수끼리 이름을 견주는 것은 없다. 같은 파일의 `functions` 목록과 실패 메시지 형식을 그대로 쓴다 | Claude |
| 범위 밖 | 짝이 없는 복수형 이름 약 19개, 저장소 함수, `PostCandidateService.buildResponses`, private `buildPostResponse` | 헷갈릴 상대가 없거나(복수형), Spring Data가 이름을 문법으로 읽거나(저장소), 단순 변환이 아니다(id로 글을 읽음) | Claude 제안, 사용자 승인 |
| CHANGELOG | 항목을 쓰지 않는다 | 동작이 바뀌지 않는 `refactor`다. 구현 때 `changelog-format` skill을 읽어 다시 확인한다 | Claude |
| PR 단위 | 이 변경만 PR 하나로 낸다. 남은 이름 결정은 이 뒤에 따로 | 사용자가 지금 고쳐 달라고 했고, 남은 결정은 아직 정해지지 않았다 | Claude(가정으로 알림) |

## 세부 계획

### 이름 변경

테스트 파일은 이름만 따라 바꾸고 단언(기대값)은 바꾸지 않는다.

| 위치 | 기존 | 신규 |
|---|---|---|
| `domain/post/PostResponseAssembler.kt:74` 선언, 호출 `PostService.kt`(3)·`PostWriteProcessor.kt`(3) | `convertToResponse` | `toResponse` |
| `domain/post/PostResponseAssembler.kt:39` 선언, 호출 `PostService.kt:166`·`PostCandidateService.kt:84`(주석 `:75` 포함) | `buildResponsesFromPosts` | `toResponseList` |
| `domain/post/PostCommentPort.kt:12` 선언, 구현 `domain/comment/CommentCountAdapter.kt:18`, 호출 `PostResponseAssembler.kt:51` | `countByPostIds` | `countMapByPostId` |
| `domain/post/PostInteractionPort.kt:16` 선언, 구현 `domain/interaction/PostInteractionAdapter.kt:31`, 호출 `PostResponseAssembler.kt:48` | `findSummaries` | `findSummaryMap` |
| `domain/member/MemberService.kt:85` 선언, 호출 `PostResponseAssembler.kt:45`·`domain/comment/CommentService.kt:103` | `findProfiles` | `findProfileMap` |
| 테스트 4개: `PostResponseAssemblerTest.kt`(20줄)·`MemberServiceTest.kt`(5)·`PostServiceTest.kt`(4)·`CommentServiceTest.kt`(1) | 위 다섯 이름 | 위 새 이름 |

### 검사

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/architecture/NamingRulesTest.kt` | `NamedFunction`에 함수를 가진 클래스의 전체 이름을 더하고, 클래스별로 묶어 이름이 `s` 하나만 다른 짝을 찾는 테스트 1개를 더한다. 실패 메시지에 "끝에 `List`·`Map`·`All`을 붙인다"를 적는다. 보지 않는 곳(컨트롤러·저장소·`tools/`·`global/config`)은 기존 `isChecked`를 그대로 따른다 |

### 문서

| 위치 | 변경 내용 |
|---|---|
| `docs/BE-ARCHITECTURE.md` §3 "함수 이름"(`:334-345`) | 규칙 둘을 더한다. ① 다른 타입으로 바꾸는 함수는 `to…`, 결과 타입의 companion에 두면 `from`. ② 하나짜리와 짝인 여러 개짜리 함수는 끝에 `List`·`Map`·`All`을 붙이고 `s`만으로 가르지 않는다. "막는 검사" 줄에 새 테스트와 못 막는 것(첫 낱말까지 다른 짝)을 적는다 |
| `docs/BE-ARCHITECTURE.md` §2 자동 검사 표(`:213` 근처) | 새 테스트 행 1개 |
| `docs/BE-ARCHITECTURE.md` `:777`·`:781`·`:803`, `docs/ACCOUNT-DELETION.md:264` | 옛 이름을 새 이름으로 |
| `docs/BE-ARCHITECTURE.md` §10 "새 클래스·함수"(`:991`) | 체크 항목 1줄: 여러 개짜리 함수의 이름 끝 |
| `docs/plans/2026-12-20-single-many-naming.md`(신규) | 이 계획의 사본. 구현·대조 뒤 결과 블록을 붙인다 |

### 절차

- 워크트리는 `worktree-procedure` skill대로 `origin/main` 기준으로 만들고 `./scripts/worktree-bootstrap.sh`를 돌린다.
- 커밋은 BE `.gitmessage` 형식(한글)으로 하나: `refactor(common): 하나짜리·여러 개짜리 함수 이름을 맞추고 테스트로 막음`(선례 #277).
- PR은 `plan-pr-procedure` skill대로 `plan-verifier` 대조 뒤 열고, 본문을 `node scripts/check-pr-body.mjs`로 확인한다.

## 영향 범위

- **바뀌지 않는 것**: 동작, API 스펙, DB. 컨트롤러·저장소·DTO를 건드리지 않아 `api-compat`·`serving-path`에 걸릴 것이 없다.
- **깨질 수 있는 것**
  - 이름을 빠뜨린 호출처와 옛 이름을 구현한 테스트용 가짜 객체 → 컴파일 오류로 바로 드러난다.
  - 문서에 남은 옛 이름 → 아래 `grep`으로 0건을 확인한다.
  - 고치지 않는 계획·CHANGELOG의 5줄에는 옛 이름이 남는다(이력이라 그대로 둔다).
- **다른 작업과 겹침**: 남아 있는 워크트리 `lambda-parameters`와 겹치는 파일이 없다(`git diff --name-only main...lambda-parameters`로 확인).
- **배포**: 병합하면 평소대로 배포 워크플로가 돈다. DB 구조 변경이 없다.

## 검증 방법

완료 조건은 "함수 5개가 새 이름이고, 새 검사가 통과하며, 동작·API 스펙·DB·테스트 단언은 그대로"다.

1. **검사가 실제로 잡는지 먼저 확인** — 검사만 넣은 상태에서 `./gradlew test --tests '*NamingRulesTest*'`가 실패하고, 메시지에
   `PostCommentPort`·`CommentCountAdapter`의 `countByPostId` / `countByPostIds`만 나오는지 본다. 실패 출력을 PR에 남긴다.
   다른 짝이 나오면 이름을 혼자 정하지 않고 멈춰 보고한다.
2. **이름 변경 뒤** — `./gradlew ktlintCheck test` 통과. Docker가 있으면 `./gradlew integrationTest`도 로컬에서 돌리고, 없으면 CI 결과로 본다.
3. **옛 이름 0건** — `src`·`docs`·`README.md`·`.claude`에서 다섯 옛 이름을 `grep`해 `docs/plans/`와 CHANGELOG 밖에 0줄인지 본다.
4. **CI** — 필수 체크 `check`·`api-compat`·`serving-path`·`pr-body` 통과.
5. **배포 뒤** — 배포 워크플로가 그 커밋에서 success인지 보고, 운영에서 피드 목록·글 상세·댓글 목록이 정상 응답하는지 확인한다
   (인증 없이 되는 조회 경로를 한 번 부르고, 안 되면 사용자에게 새로고침 한 번을 부탁한다).

## 남은 것

- `getX` / `findXs`처럼 첫 낱말까지 다른 짝은 새 검사가 잡지 못한다. 문서 규칙과 리뷰로 본다.
- 짝이 없는 복수형 이름 약 19개와 `PostCandidateService.buildResponses`는 그대로다.
- 이름 점검의 나머지(`resolveIds`, `forgetMember`, 잡이 부르는 함수, 두 뜻 낱말, 동사 사전)와 다른 결정(②·③·⑤~⑧)은 이 PR 뒤에
  하나씩 정한다.
