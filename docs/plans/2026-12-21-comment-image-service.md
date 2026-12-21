# 댓글 이미지 정리를 `CommentService`에서 `CommentImageService`로 뗌

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #322 · 2026-12-21 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): 문서 동기화 — `docs/PAGINATION.md`의 `CommentService.kt` 줄 번호(계획은 `docs/DEPLOY.md`만 적었다)와 두 문서의
  "마지막 검토" 줄, `docs/BE-ARCHITECTURE.md` §3의 나누는 예를 두 줄로 나눔
- 계획에 없던 변경(보강): `CommentImageServiceTest`에 옮긴 테스트가 쓰는 보조 함수 두 개의 사본과 클래스 설명 주석을 둠

<!-- plan-result:end -->

> 댓글에 붙은 이미지 파일을 지워도 되는지 판단하고 지우는 일을 새 클래스 `CommentImageService`로 옮긴다. API·DB·지우는 조건은 그대로다.
> BE PR 하나다.

## Context

BE 이름·구조 규칙을 하나씩 정하는 중이고, 이 계획은 여덟 항목 중 ⑧ "클래스·함수 크기 기준"의 뒷부분이다(2026-12-21 대화). 앞부분인
참고 숫자는 문서 PR #321에 적었다.

- **`CommentService`가 기준을 넘는다** — 생성자로 받는 부품이 11개다(참고 숫자 10개). 줄 수는 빈 줄과 주석을 빼고 400줄이다(참고 숫자 600줄).
- **따로 이름 붙일 수 있는 일이 섞여 있다** — 이미지 정리가 함수 9개, 37줄이다. `ImageUploadService`와 `CommentPostEventListener`는 이 일
  때문에만 `CommentService`를 부른다.
- **지금 알려진 버그는 없다** — 최근 6개월 커밋 45개 중 10개가 이 부분을 건드렸고, 그중에 남의 이미지까지 지워지던 문제의 수정(#66)이 있다.
  얻는 것은 이미지 삭제 규칙을 한 파일에서 읽고 고칠 수 있다는 점이다.

```mermaid
flowchart LR
    subgraph 지금
      A1[CommentPostEventListener] --> S1[CommentService<br/>댓글 + 이미지 정리]
      B1[ImageUploadService] --> S1
      C1[CommentController] --> S1
    end
    subgraph 바꾼 뒤
      C2[CommentController] --> S2[CommentService<br/>댓글]
      S2 --> I2[CommentImageService<br/>이미지 정리]
      A2[CommentPostEventListener] --> I2
      B2[ImageUploadService] --> I2
    end
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 지금 뗄지 | 이미지 정리만 뗀다 | 기각: 지금은 그대로 — Claude의 추천이었다. 막을 문제가 없고 줄어드는 양이 작다는 이유다 | 사용자 |
| 클래스 이름 | `CommentImageService` | 기각: `CommentImageCleaner` — 하는 일 셋 중 둘이 묻는 말에 답하는 일이고, `UploadedImageCleaner`와 헷갈린다 | 사용자 |
| 댓글을 지우거나 고칠 때 부르는 함수 | `deleteUnusedImages(commentId, previousContent, newContent)` 하나로 합친다 | 기각: `deleteImagesForComment` — 고칠 때도 모두 지우는 것처럼 읽힌다. 기존 함수를 공개로만 바꾸는 안은 `CommentService`가 여전히 세 단계 순서를 알아야 해서 뗀 뜻이 준다 | 사용자(이름), Claude(합치기, 질문 본문에 밝힘) |
| `findAllContent` | `CommentService`에 남긴다 | 이미지가 아니라 댓글 본문을 읽는 함수다. 그래서 `OrphanImageGCService`는 바뀌지 않는다 | Claude(질문 본문에 밝힘) |
| 트랜잭션 | 클래스에 `@Transactional(readOnly = true)`, `deleteUnusedImages`에만 `MANDATORY` | 새 코드의 규칙(BE-ARCHITECTURE §6)을 따른다. 트랜잭션 밖에서 부르면 커밋 뒤에 지운다는 약속이 깨지므로 막는다(선례: `CommentPostEventListener`, `PostLookupService.kt:40`) | Claude |
| 주소를 찾는 정규식 `URL_REGEX` | `CommentImageService.kt`에 `internal`로 하나만 두고 `CommentService`도 쓴다 | 복사본을 하나 더 만들지 않는다. `OrphanImageGCService`의 것은 다른 패키지에 원래 있던 것이라 두고 간다 | Claude |
| 응답을 만드는 부분(49줄) | 이번에 떼지 않는다 | 사용자가 "이미지 지우기만"으로 정했다 | 사용자 |
| CHANGELOG | 쓰지 않는다 | 사용자에게 닿지 않는 `refactor` | Claude |

비슷한 이름 확인: `deleteUnusedImages`는 같은 클래스의 `isImageInUse`와 뜻이 짝을 이루고, 정리 잡의 `purgeOrphans`와는 동사가 다르다.
`CommentImageService`와 `ImageUploadService`는 앞말이 달라 구분된다.

## 세부 계획

### 코드 (`src/main/kotlin/com/example/linksphere/domain/` 아래)

| 위치 | 변경 내용 |
|---|---|
| `comment/CommentImageService.kt`(신규) | `@Service`. 부품 5개(`CommentRepository`, `MemberService`, `SupabaseStorageClient`, `UploadedImageUrls`, `ApplicationEventPublisher`). 공개 함수 넷: `isManagedImage`, `isImageInUse`, `deleteImagesForPost`, `deleteUnusedImages`. 나머지(`extractManagedImageUrls`, `deleteImagesAfterCommit`, `isReferencedOutsideComment`, `isReferencedOutsidePost`, `referenceKey`)는 `private` 그대로 옮긴다. 설명 주석도 함께 옮긴다 |
| `comment/CommentService.kt` | 위 함수들을 빼고 `SupabaseStorageClient`·`UploadedImageUrls` 대신 `CommentImageService`를 받는다(부품 11개 → 10개). `deleteComment`는 지금 주소를 뽑던 자리에서 `deleteUnusedImages(commentId, comment.content, newContent = "")`를 부른다. `updateComment`는 고치기 전 본문을 들고 있다가 저장한 뒤 부른다. `extractFirstNonImageUrl`은 `commentImageService.isManagedImage`를 쓴다 |
| `comment/CommentPostEventListener.kt`, `upload/ImageUploadService.kt` | `CommentImageService`를 받아 부른다 |
| `CommentRepository.kt`, `member/MemberRepository.kt`, `member/MemberService.kt`, `auth/AuthService.kt`, `auth/PasswordResetService.kt` | 이미지 삭제를 가리키는 주석의 클래스 이름만 고친다(줄 수는 그대로) |

`deleteUnusedImages`의 조건은 지금과 같다. 이전 본문에 있던 우리 이미지 중에서 새 본문에 남아 있거나, 다른 댓글이나 아바타가 쓰는 것을
빼고 커밋 뒤에 지운다. `deleteComment`에서는 지우기 예약이 DB 삭제보다 앞에 놓이지만, 실제 삭제는 둘 다 커밋 뒤에만 일어나고 롤백되면
일어나지 않는다.

### 테스트 (`src/test/kotlin/com/example/linksphere/` 아래)

| 위치 | 변경 내용 |
|---|---|
| `domain/comment/CommentServiceTest.kt` | 진짜 `CommentImageService`를 지금의 mock들로 만들어 넣는다. 댓글 삭제·수정의 이미지 테스트는 단언을 고치지 않고 그대로 둔다 |
| `domain/comment/CommentImageServiceTest.kt`(신규) | `deleteImagesForPost` 테스트 3개를 단언 그대로 옮긴다 |
| `CommentPostEventListenerTest`, `ImageUploadServiceTest`, `ImageUploadIntegrationTest` | mock의 클래스를 `CommentImageService`로 바꾼다 |
| `@Import(CommentService::class, …)`를 쓰는 통합 테스트 12개 안팎 | 목록에 `CommentImageService::class`를 더한다. 단언은 고치지 않는다 |

### 문서

| 위치 | 변경 내용 |
|---|---|
| `docs/BE-ARCHITECTURE.md` | §3 "클래스와 함수가 커졌을 때"의 나눈 예에 이 사례를 더하고, §7-6의 `CommentService.deleteComment` 이미지 삭제를 `CommentImageService.deleteUnusedImages`로 고친다. "마지막 검토" 줄 |
| `README.md` | 파일 트리에 `CommentImageService.kt` 한 줄 |
| `docs/DEPLOY.md` 871번째 줄 | `CommentService`의 줄 번호(175·243 부근)가 바뀌면 맞춘다 |
| `docs/plans/2026-12-21-comment-image-service.md`(신규) | 이 계획의 사본. 대조 뒤 결과 블록을 붙인다 |

### 절차

- #321이 같은 문서를 고치므로 #321이 병합된 `main`에서 워크트리를 만든다. #321의 병합 승인은 따로 받는다.
- 커밋은 하나: `refactor(comment): 댓글 이미지 정리를 CommentImageService로 뗌`.
- PR을 열기 전에 `plan-verifier`로 대조한다. 병합은 사용자 승인 뒤 squash로 한다.

## 영향 범위

- **바뀌지 않는 것**: API 스펙, DB, 이벤트의 모양, 이미지를 지우는 조건, 패키지 사이의 방향(`upload → comment` 그대로).
- **깨질 수 있는 것**
  - 조건을 잘못 옮기면 남이 쓰는 이미지 파일이 지워진다. 기존 단언을 고치지 않은 테스트가 이것을 지킨다.
  - 통합 테스트의 `@Import`에서 빠뜨리면 빈을 못 만들어 그 테스트가 바로 실패한다.
- **다른 작업과 겹침**: 열린 BE PR은 #321과 Dependabot #299·#301·#302뿐이고, Dependabot PR은 이 파일들을 고치지 않는다.

## 검증 방법

완료 조건은 "이미지 정리 코드가 `CommentImageService`에만 있고, 기존 이미지 테스트의 단언이 하나도 바뀌지 않은 채 통과하며, API와 DB가
그대로"다.

1. `./gradlew ktlintCheck test shadowJar` 통과.
2. 통합 테스트 통과: `domain.comment.*`, `domain.upload.*`, `PostDeleteCommentImageIntegrationTest`, `PostAuthorFilterIntegrationTest`,
   `PostCategoryIntegrationTest`, `QueryCountBaselineIntegrationTest`(조회 수가 그대로인지).
3. 구현을 일부러 두 번 깨서 테스트가 실패하는지 본다. 다른 곳에서 쓰는지 보는 조건을 뺐을 때와, 새 본문에 남은 이미지를 거르는 조건을 뺐을
   때다. 확인한 뒤 되돌린다.
4. diff에서 옮긴 테스트와 남긴 테스트의 단언이 그대로인지 확인한다.
5. CI 필수 체크 `check`·`api-compat`·`serving-path`·`pr-body` 통과.
6. 배포 성공 뒤 운영 글 목록과 댓글 목록 200, 새 오류 로그 없음. 이미지 삭제는 쓰기라 운영에서 직접 해 보지 않고 위 통합 테스트로 본다.

## 남은 것

없음
