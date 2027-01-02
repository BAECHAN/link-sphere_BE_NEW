# 지우는 범위와 시점을 정하는 조건 7개에 테스트 더하기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #395 · 2027-01-03 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈·미구현·계획에 없던 변경 없음

<!-- plan-result:end -->

> 빠지면 피해가 큰 조건 83개를 재 보니 기존 테스트가 8개를 놓쳤다. 그중 피해가 큰 7개에 테스트를 더한다. BE 테스트만 바뀌고 서비스 동작은 그대로다.

## Context

#382와 #385는 "남의 것을 바꿀 수 있는가"를 봤다. 그 밖에도 빠지면 피해가 큰 조건(기간, 공개 범위, 이미지 삭제 등)이 있어, 기존 테스트가 그 실수를 잡는지 쟀다(2027-01-02~03, main `4b24802c`의 임시 복제본).

- 조건 83개를 하나씩 지우고 관련 테스트를 돌렸다. **75개는 잡고 8개는 놓쳤다.**
- 놓친 8개를 한꺼번에 지우고 단위·통합 테스트 2,012개를 모두 돌려도 전부 통과했다.
- 그 뒤 main에 들어온 변경(#387·#389·#391·#392·#394)은 이 8개 조건을 고치지 않았다.

운영 코드에는 지금 8개 모두 조건이 들어 있다. 조건이 사라졌을 때 알려 줄 테스트가 없을 뿐이다.

| 놓친 조건 | 빠지면(코드로 확인, 화면 재현은 안 함) | 이번에 |
|---|---|---|
| 탈퇴 유예 14일 `MemberRepository.findIdsPendingPurge`·`claimForPurge` | 신청한 사람이 14일을 기다리지 않고 다음 정리 때 영구 삭제된다 | 더함 |
| 폴더 삭제 `BookmarkFolderItemRepository.deleteByFolderId` | 모든 회원의 폴더에서 담은 글이 빠진다 | 더함 |
| 댓글 삭제 `CommentReactionRepository.deleteByCommentId` | 서비스의 모든 댓글 좋아요가 사라진다 | 더함 |
| 글 좋아요 취소 `PostReactionRepository.deleteByUserIdAndPostId` | 그 글의 좋아요가 모두 사라진다 | 더함 |
| 댓글 좋아요 취소 `CommentReactionRepository.deleteByUserIdAndCommentId` | 그 댓글의 좋아요가 모두 사라진다 | 더함 |
| 이미지 정리 `UploadedImageRepository.findIdsCreatedBefore` | 댓글을 쓰는 중에 올린 사진이 지워진다 | 더함 |
| 글 삭제 `CommentImageService.isReferencedOutsidePost` | 댓글 사진을 프로필로 쓰던 사람의 사진이 사라진다 | 더함 |
| 관리자 사이트 로그인 끊기 `MemberSessionRepository.revokeAllActiveForMemberOnSite` | 다른 관리자가 다시 로그인한다 | 뺌 |

놓친 이유는 대부분 같다. 테스트 데이터에 **지워지면 안 되는 것이 없어서** 범위가 넓어져도 결과가 같다.

```mermaid
flowchart LR
    subgraph 지금
        A1["폴더 A만 준비"] --> B1["폴더 A 삭제"] --> C1["조건이 빠져도 결과가 같음<br/>통과 (못 잡음)"]
    end
    subgraph 개선 후
        A2["폴더 A와 B를 준비"] --> B2["폴더 A 삭제"] --> C2["조건이 빠지면 B도 비워짐<br/>실패 (잡음)"]
    end
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

사용자가 정한 것은 놓친 곳에 테스트를 더하는 것이다. 아래는 Claude가 정했다.

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 더할 범위 | 7개. 관리자 로그인 끊기는 뺀다 | 다시 로그인하면 되는 정도다. #385에서 관리자 로그인 중간 단계를 뺀 것과 같은 기준이다 |
| 놓을 자리 | 이미 있는 테스트 파일 6개 | 준비 데이터와 컨테이너를 그대로 쓴다. 한 파일에 모으면 같은 준비를 다시 만들어야 한다 |
| 좋아요 취소 2개 | `OtherMemberAccessIntegrationTest`의 표에 줄을 더한다 | 북마크 해제는 이미 이 방식(`ignored`)으로 잡는다. 좋아요 취소는 "비공개 글이면 거절"만 보고 있었다. 저장소 테스트로 따로 만들면 같은 확인이 두 곳에 생긴다 |
| 폴더·댓글 삭제, 이미지 정리 | 저장소 함수를 바로 부른다 | 조건이 SQL 한 줄에 있고, 같은 파일들이 이미 그렇게 확인한다. 서비스가 이 함수를 부르는지는 기존 단위 테스트가 본다 |
| 탈퇴 유예 | 정리 작업 전체(`AccountPurgeService.purgeExpired`)와 영구 삭제(`purge`)를 둘 다 부른다 | 기간 확인이 두 곳에 있다. 전체만 보면 한 곳이 빠졌을 때 어느 쪽인지 놓칠 수 있다 |
| 새로 만드는 함수 | 없음. `ignored`에 이름을 구분하는 `case` 인자만 더한다 | `rejectedWith`에 이미 같은 인자가 있다. 없으면 같은 API의 두 경우가 실패 목록에 같은 이름으로 나온다 |

## 세부 계획

BE 저장소 PR 하나다. 경로는 `src/test/kotlin/com/example/linksphere/` 아래다.

| 위치 | 변경 내용 |
|---|---|
| `domain/member/AccountPurgeResidueIntegrationTest.kt` | 테스트 1개. `AccountPurgeService`를 `@Import`에 더함 |
| `architecture/OtherMemberAccessIntegrationTest.kt` | 준비 데이터에 `owner`의 글 좋아요와 댓글 좋아요를 더함. 표에 `deletePostLike`·`deleteCommentLike`를 공개 글로 부르는 줄을 하나씩 더함. `ignored`에 `case` 인자 |
| `domain/interaction/BookmarkRepositoryIntegrationTest.kt` | 테스트 1개(이미 있는 `folderA`·`folderB` 사용) |
| `domain/comment/CommentReactionRepositoryIntegrationTest.kt` | 테스트 1개 |
| `domain/upload/ImageUploadIntegrationTest.kt` | 테스트 1개 |
| `domain/comment/CommentImageServiceTest.kt` | 테스트 1개 |
| `docs/plans/2027-01-03-delete-scope-tests.md` (신규) | 이 계획의 사본 |

`CHANGELOG.md`는 쓰지 않는다(사용자에게 닿는 변경이 없는 `test` 커밋). `docs/BE-ARCHITECTURE.md` §8의 설명은 그대로 맞아서 고치지 않는다.

| 테스트 | 하는 일 | 기대 |
|---|---|---|
| `탈퇴를 신청한 지 14일이 안 된 회원은 정리하지 않는다` | `leaver`는 15일 전, `stayer`는 13일 전에 신청한 것으로 두고 정리 실행. 이어서 `stayer`에게 `purge`를 바로 부름 | 정리 결과는 1명 삭제, 건너뜀 0. `purge`는 `false`. `stayer`의 이메일은 그대로 |
| `deletePostLike`·`deleteCommentLike` - 공개 글 | 남이 좋아요 취소를 부른 뒤 주인이 부름 | 남이 부르면 모든 표가 그대로, 주인이 부르면 바뀜 |
| `폴더를 지우면 그 폴더에 담은 것만 빠진다` | 한 글을 두 폴더에 담고 `folderA`로 `deleteByFolderId` | 1개가 지워지고 `folderB`는 남음 |
| `댓글 좋아요를 모두 지워도 다른 댓글의 좋아요는 남는다` | 댓글 두 개에 좋아요를 넣고 하나로 `deleteByCommentId` | 다른 댓글의 좋아요 1개가 남음 |
| `올린 지 24시간이 지난 기록만 정리 대상으로 찾는다` | 25시간 전과 23시간 전 기록을 넣고 24시간 전 기준으로 찾음 | 25시간 전 것만 나옴 |
| `deleteImagesForPost 는 누군가 아바타로 쓰는 이미지를 지우지 않는다` | 댓글에 사진 두 장, 하나는 누군가의 프로필 사진 | 프로필로 쓰지 않는 사진만 지움 |

### 순서

1. BE 워크트리를 만든다(`worktree-procedure` skill).
2. 테스트를 더하고 통과하는지 본다. 지금 코드에서 실패하면 실제 결함이므로 고치지 않고 **멈춰서 알린다**.
3. 아래 "일부러 깨 보기"를 하고 되돌린다.
4. 계획 사본을 넣고 `plan-verifier`로 대조한 뒤 PR을 연다.
5. CI를 확인하고, 병합은 사용자 승인을 받는다.
6. 병합·배포를 확인하고 워크트리를 정리한다.

## 영향 범위

- **화면·API·DB**: 바뀌지 않는다. `src/main`은 고치지 않는다.
- **기존 단언**: 바꾸지 않는다. `OtherMemberAccessIntegrationTest`는 준비 데이터가 두 줄 늘어 기존 경우도 모두 다시 확인한다.
- **배포**: `src/**`가 바뀌어 병합하면 같은 운영 코드가 다시 배포된다.
- **CI 시간**: 새 테스트 컨테이너는 없다. 확인하는 경우가 7개 는다.

## 검증 방법

| 확인 | 방법 | 기대 |
|---|---|---|
| 바꾼 통합 테스트 | `./gradlew integrationTest`에 바꾼 클래스 5개를 `--tests`로 지정(Docker 필요) | 통과 |
| 바꾼 단위 테스트 | `./gradlew test --tests '*CommentImageServiceTest'` | 통과 |
| 형식 | `./gradlew ktlintCheck` | 통과 |
| 전체 | PR CI | 통과 |
| 배포 | 병합한 커밋의 배포 워크플로와 운영 헬스 체크 | 성공, 200 |

**일부러 깨 보기** — 하나씩 깨고 실패 출력을 PR에 남긴 뒤 되돌린다. 탈퇴 유예는 두 곳이라 모두 8번이다.

| 깨는 것 | 실패해야 하는 것 |
|---|---|
| `findIdsPendingPurge`의 기간 조건 | 탈퇴 유예(건너뜀이 1이 됨) |
| `claimForPurge`의 기간 조건 | 탈퇴 유예(`purge`가 `true`가 됨) |
| 글 좋아요 취소의 회원 조건 | `deletePostLike` - 공개 글 |
| 댓글 좋아요 취소의 회원 조건 | `deleteCommentLike` - 공개 글 |
| 폴더 삭제의 폴더 조건 | 폴더 삭제 |
| 댓글 삭제의 댓글 조건 | 댓글 좋아요 |
| 이미지 정리의 기간 조건 | 이미지 정리 |
| 글 삭제의 프로필 사진 확인 | 프로필 사진 |

**완료 조건**: 새 테스트가 통과하고, 8번 모두 표의 테스트가 단언으로 실패하며(서버가 뜨지 않아 실패한 것은 세지 않는다), `git diff origin/main -- src/main`이 비어 있고, PR CI와 배포가 성공한다.

## 남은 것

- **그대로 두는 것**: 관리자 사이트 로그인 끊기의 회원 조건.
- **재지 않은 것**: 83개는 Claude가 코드를 읽고 고른 것이라 모든 조건은 아니다. 새로 만드는 삭제 쿼리에 이런 테스트를 빠뜨려도 알려 주는 검사는 없다.
