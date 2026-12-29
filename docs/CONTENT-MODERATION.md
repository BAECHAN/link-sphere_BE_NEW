# Link-Sphere BE — 신고와 글·댓글 숨기기 (2026-12-27)

> **문서 성격**: 서사형(설명) — 회원이 글과 댓글을 신고하고, 운영자가 숨기거나 되돌리거나 완전히 지우고, 그 결과를 알리고 이의를 받는 기능이 왜 있고
> 어떻게 움직이는지, 운영자가 무엇을 지키는지를 기록한다. 법률 의견이 아니라 개발자가 법과 약관을 읽고 내린 판단이다.
>
> **대상 독자**: 이 레포 BE를 처음 보거나, 글과 댓글을 읽는 조회를 새로 만드는 개발자. 신고를 보고 숨길지 판단하는 운영자.
>
> **읽고 나면**: 신고가 어떻게 들어와 닫히는지, 숨긴 글과 댓글이 누구에게 어떻게 보이는지, 누가 어떤 알림을 받는지 안다. 신고 이유나 숨긴 이유,
> 알림의 종류를 더하거나 새 조회를 만들 때 무엇을 함께 고치는지 알고(§8), 숨기거나 지우기 전과 뒤에 할 일을 찾을 수 있다(§7-1, §7-2).
>
> **마지막 검토**: 2026-12-29 (결과를 알리는 알림과 이의를 더함). 같은 날 앞서 (신고, 신고를 닫는 방법, 완전히 지우기를 더함). 2026-12-28 (처음 씀 — 숨기기와 되돌리기)

## 1. 쉬운 설명

회사 게시판에 누가 문제 있는 종이를 붙였다고 하자. 지나가던 사람은 종이에 손대지 않고, 관리하는 사람의 상자에 쪽지를 넣는다. 종이를 붙인
사람이 그 사이 글을 고칠 수 있어서, 쪽지에는 그때 적혀 있던 글도 베껴 넣는다. 누가 쪽지를 넣었는지는 관리하는 사람만 안다. 이것이 신고다.

관리하는 사람이 종이를 찢어 버리면, 잘못 판단했을 때 되돌릴 수 없고 붙인 사람은 왜 없어졌는지도 모른다. 그래서 종이를 떼어 붙인 사람의
서랍에 넣고, 이유를 적은 쪽지를 함께 둔다. 지나가는 사람에게는 보이지 않고, 붙인 사람은 종이와 이유를 본다. 잘못 뗐으면 다시 붙이면 된다.
이것이 숨기기다. 찢어 버리는 것은 가지고 있는 것만으로 죄가 되는 사진(불법촬영물)뿐이다.

종이를 뗐으면 붙인 사람과 쪽지를 넣은 사람에게 저마다 알린다. 붙인 사람은 "잘못 뗐다"고 한 번 답장할 수 있다. 관리하는 사람은 다시 보고, 종이를
도로 붙이거나 그대로 두는 까닭을 적어 준다. 이것이 알림과 이의다.

숨기기는 글과 댓글을 지우지 않고 볼 수 있는 사람만 바꾼다. 댓글은 대화 중간에 있어서, 뗀 자리에 "운영자가 숨긴 댓글이에요."를 남긴다.
자리까지 없애면 아래에 달린 답글이 무엇에 대한 답인지 알 수 없다.

```mermaid
flowchart TD
  M["회원: POST /report<br/>글이나 댓글 + 이유"] --> C{"신고할 수 있나<br/>데모 계정이 아니고 이메일을 인증했고<br/>볼 수 있는 남의 것이고 하루 20건 안"}
  C -->|"아니요"| X["403·404·400·429"]
  C -->|"예"| S["DB 쓰기: 신고 content_reports<br/>이유 + 신고할 때의 글자"]
  S --> G["관리자: GET /admin/report<br/>같은 글의 신고는 카드 하나, 급한 이유부터<br/>DB 쓰기: 연 기록 admin_access_logs"]
  G --> J{"운영자가 보고 판단"}
  J -->|"문제없음"| N["POST /admin/report/dismissal<br/>신고만 닫고 신고한 회원에게 알림"]
  J -->|"원칙에 어긋남"| H["PUT …/hide<br/>DB 쓰기: hidden_reason, content_hides<br/>+ 신고를 닫고 쓴 회원과<br/>신고한 회원에게 알림 notifications"]
  J -->|"불법촬영물"| D["DELETE /admin/post/{id}, /admin/comment/{id}<br/>글·댓글, 사진 파일, 신고할 때의 글자를 지움<br/>되돌릴 수 없음. 쓴 회원과 신고한 회원에게 알림"]
  H --> V{"누가 읽나"}
  V -->|"쓴 사람"| W["그대로 보이고<br/>이유가 붙음"]
  V -->|"다른 사람이 글을"| P["목록에서 빠지고<br/>주소로 열면 404 POST_HIDDEN"]
  V -->|"다른 사람이 댓글을"| T["자리와 쓴 시각만 보임"]
  W -->|"잘못 숨겼다고 생각하면"| A["POST /appeal, 숨겨져 있는 동안 한 번<br/>DB 쓰기: 숨긴 기록에 까닭을 적음"]
  A --> Q{"운영자가 다시 봄<br/>GET /admin/appeal"}
  Q -->|"DELETE …/hide"| B["되돌림: 다시 모두에게 보임<br/>쓴 회원과, 숨겼다고 알린 회원에게 알림"]
  Q -->|"POST /admin/appeal/{hideId}/rejection"| K["그대로 둠<br/>쓴 회원에게 까닭과 함께 알림"]
```

신고가 없어도 관리자 API로 바로 숨기거나 지울 수 있고, 이의가 없어도 되돌릴 수 있다. 숨기고 되돌리는 주소는 `/admin/post/{id}/hide`와 `/admin/comment/{id}/hide`다.

## 2. 전제 지식

- **가정한다**: Spring Boot·JPA 기본기, 글을 볼 수 있는지 한 곳에서 정하는 구조([`BE-ARCHITECTURE.md`](./BE-ARCHITECTURE.md) §7-10),
  역할과 권한(같은 문서 §5).
- **가정하지 않는다**: 답글이 있는 댓글을 지우면 자리가 남는 방식은 FE 레포
  [`COMMENT.md`](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/COMMENT.md)에, 관리자 사이트의 로그인은
  `BE-ARCHITECTURE.md` §5에, 사진 하나가 파일 셋(원본과 크기별 사본 둘)으로 저장되는 방식은 [`DEPLOY.md`](./DEPLOY.md) 15장에 있다.

## 3. 사용한 도구·기술

**기능 자체**

- 조건부 UPDATE(`WHERE hidden_reason IS NULL`, `WHERE resolved_at IS NULL`) — 이미 숨긴 것을 덮어쓰지 않고, 이미 닫은 신고의 결과를 바꾸지
  않는다. 숨길 때는 바뀐 행 수로 지금 숨긴 것인지 안다.
- Postgres advisory lock(`AdvisoryLock`) — 같은 대상의 일을 한 줄로 세운다. 행이 아니라 이름에 거는 잠금이다.
- 조건을 단 유일 색인 — `uq_content_hides_open_target`은 되돌리지 않은 기록이 대상마다 하나만, `uq_content_reports_open`은 처리하지 않은 신고가
  회원과 대상마다 하나만 있게 한다. `uq_notifications_comment_recipient`는 댓글·답글 알림만 댓글마다 하나로 묶는다.

**구현·검증 과정에서 쓴 도구**

- Testcontainers Postgres 17(`@PostgresIntegrationTest`), `EXPLAIN`.

## 4. 왜 만들었나

회원이 문제 있는 글을 보아도 운영자에게 알릴 길이 없었고, 관리자 사이트에는 글과 댓글을 내리는 기능이 없었다. 남은 방법은 운영 DB에서 행을
지우는 것인데, 지우면 되돌릴 수 없고 쓴 사람은 이유를 알 수 없다.

국내 기준 가운데 두 가지를 따랐다.

- 권리를 침해했다는 요청을 받으면 지체 없이 조치하고 양쪽에 알린다. 임시로 막는 기간은 30일 이내다
  ([정보통신망법 제44조의2](https://www.law.go.kr/LSW/lsInfoR.do?lsiSeq=290001&efYd=20261002&chrClsCd=010202)).
- 이용을 제한할 때는 사유와 이의를 신청하는 방법을 알린다
  ([모바일게임 표준약관 제20조·제21조](https://www.ftc.go.kr/www/downloadBbsFile.do?atchmnflNo=14860)). 게임이 아닌 우리에게는 참고
  기준이다.

그래서 지우지 않고 숨기며, 숨길 때마다 이유를 꼭 고르게 했다. 되돌릴 수 있어야 "임시로" 막을 수 있고, 이유가 있어야 알릴 수 있다.

신고가 많아도 저절로 숨기지 않는다. 신고는 운영자에게 알리는 것이고, 숨길지는 운영자가 글을 보고 정한다. 수만 보고 숨기면 여럿이 짜고
신고해 멀쩡한 글을 내릴 수 있다.

## 5. 구조

### 5-1. 누구에게 어떻게 보이나

| 보는 사람 | 숨긴 글 | 숨긴 댓글 |
| --- | --- | --- |
| 쓴 사람 | 그대로 보이고 이유가 붙는다. 고치거나 지울 수 있고, 고쳐도 숨김은 풀리지 않는다 | 그대로 보이고 이유가 붙는다. 고치거나 지울 수 있고, 좋아요와 답글은 남길 수 없다 |
| 다른 회원과 로그인하지 않은 사람 | 목록·검색·북마크함·"내 댓글"·알림함에서 빠진다. 주소로 열면 404 `POST_HIDDEN`이고, 권리 침해 요청으로 숨겼으면 `POST_HIDDEN_FOR_RIGHTS`다 | 자리가 남는다. 본문은 안내 문구로 바뀌고, 이름·사진·링크 카드·좋아요는 비운다. 쓴 시각과 아래에 달린 답글은 보인다. 그 댓글이 달렸다고 알린 알림은 지운다(§5-8) |
| 관리자 | 글 목록 API(`GET /admin/post`), 신고 목록 API(`GET /admin/report`), 요청 목록 API(`GET /admin/appeal`)의 응답에 이유가 실린다. 숨긴 뒤 비공개로 바뀐 글에도 실어, 되돌릴 글을 찾을 수 있다. 관리자 사이트의 화면에는 아직 보이지 않는다(§11) | 신고된 댓글은 신고 목록 API에서, 다시 봐 달라는 답을 기다리는 댓글은 요청 목록 API에서 본다. 둘 다 아닌 댓글을 보는 API는 없다 |

- **비밀번호를 공개한 데모 계정이 쓴 것**은 쓴 사람에게도 남에게처럼 가린다(`hidden_from_author`). 누구나 그 계정으로 들어와 쓴 사람으로
  볼 수 있다. 고치기·공개 범위 바꾸기·지우기도 막는다. 고치기의 응답에 글 전체가 실려, 조회만 막으면 그 길로 읽힌다. 응답을 못 받아 같은
  등록 키로 글 등록을 다시 보낸 경우도 같아서 막는다.
- **비공개이면서 숨긴 글**은 남에게 없는 글(`POST_NOT_FOUND`)로 답한다. 숨겼다고 하면 비공개 글이 있다는 것이 드러난다.
- **글이 보이는 조건**은 `PostVisibility` 한 곳에 있다. 조회마다 손으로 적으면 하나를 빠뜨린다.
- **숨긴 댓글은 지운 댓글보다 더 비운다.** 지운 댓글은 쓴 사람의 이름과 사진을 그대로 보낸다. 숨긴 댓글까지 그러면 욕설이 가려져도 누가 썼는지
  남고, 링크 카드를 남기면 광고 링크가 그대로 보인다. 쓴 사람 칸은 빼지 않고 빈 값을 보낸다 — 이 칸이 꼭 있다고 믿는 옛 화면이 깨지지 않는다.
- **댓글 수에는 센다.** 자리가 남아 있다. 지운 댓글과 같다.
- **지우는 것이 숨기는 것보다 먼저다.** 답글이 있는 숨긴 댓글을 쓴 사람이 지우면 자리에는 "삭제된 댓글입니다."가 보이고, 숨긴 이유는 댓글에서
  지운다. 이렇게 자리만 남은 댓글은 신고하거나 숨기거나 되돌리거나 완전히 지울 수 없다(404).

### 5-2. 네 곳에 나눠 적는 이유

| 어디에 | 무엇을 | 왜 따로 두나 |
| --- | --- | --- |
| `posts`·`comments`의 두 칸 | 지금 숨겨져 있는지와 그 이유 | 목록 조회가 다른 표를 함께 읽지 않고 거른다 |
| `content_hides` | 숨길 때마다 한 행: 이유, 관리자만 보는 메모, 되돌린 때, 이의와 답 | 되돌린 뒤에도 남고, 쓴 사람이 글을 지워도 남는다 |
| `content_reports` | 신고마다 한 행: 이유와 설명, 신고할 때의 글자, 처리한 때와 결과 | 숨기지 않고 끝나는 신고도 있고, 글 하나에 신고가 여러 건일 수도 있다 |
| `admin_actions` | 어느 관리자가 언제 했는지 | 관리자가 하는 다른 일과 같은 표에 모은다 |

숨길 때는 네 곳과 알림(`notifications`)을 같은 트랜잭션에서 쓴다. 하나가 실패하면 모두 되돌려진다. 이미 숨긴 것을 다시 숨기면 이유와 메모를
바꾸지 않고 200으로 답한다. 숨긴 기록과 관리자 기록도 늘지 않고, 처리하지 않은 신고가 남아 있으면 그것만 닫고 그 회원에게만 알린다. 이유를
바꾸려면 되돌린 뒤 다시 숨긴다.

### 5-3. 저절로 풀리지 않게 하는 장치

- **읽기만 하는 칸**: 두 칸은 엔티티에서 읽기만 한다(`insertable = false, updatable = false`). 숨기기 전에 글을 읽어 둔 요청이 뒤늦게
  저장해도 옛 값으로 덮지 않는다. `posts.og_image_thumbnail`과 같은 방식이다.
- **조건을 단 UPDATE**: 숨기기와 되돌리기는 저장소의 `updateHidden`·`clearHidden`으로만 한다. 숨기는 조건에는 "지우지 않은 댓글"도 들어 있어,
  지우는 요청과 겹쳐도 자리만 남은 댓글에 이유가 적히지 않는다.
- **한 줄로 세우기**: 신고, 신고 닫기, 숨기기, 되돌리기, 이의와 답, 완전히 지우기는 대상을 읽기 전에 `moderation:<종류>:<id>`라는 이름을 잠근다. 숨기기가
  끝나기 전에 되돌리기가 오면(또는 그 반대면) 뒤에 온 요청은 아직 바뀌지 않은 값을 보고, 할 일이 없다고 여긴 채 성공으로 끝나기 때문이다.
  숨기는 사이에 들어온 신고가 처리되지 않은 채 남는 일과, 되돌린 것에 "그대로 두기로 했다"고 답하는 일도 막는다. 다른 대상끼리는 기다리지
  않는다.
- **잠그는 순서**: 댓글을 숨기거나 완전히 지울 때는 그 글부터 붙잡는다(`PostLookupService.holdAgainstDeletion`). 글 삭제가 글 → 댓글 순서로
  잠그므로, 거꾸로 잡으면 서로 기다리다 한쪽이 실패할 수 있다. 신고 여러 건을 한 번에 닫을 때는 대상이 여럿일 수 있어 id 순서로 잠근다. 이유는
  같다.

### 5-4. 신고할 때

위에서부터 차례로 본다. 1번은 컨트롤러의 `@PreAuthorize`가, 나머지는 `ReportService.report`가 본다. 글과 댓글이 같다.

| 순서 | 확인하는 것 | 아니면 |
| --- | --- | --- |
| 1 | 신고할 수 있는 역할인가(`REPORT_CREATE`). 비밀번호를 공개한 데모 계정에는 없다 | 403 `ACCESS_DENIED` |
| 2 | 이메일을 인증했나 | 403 `EMAIL_NOT_VERIFIED` |
| 3 | 이유가 '내 권리 침해'나 '기타'면 설명을 적었나. 이유만으로는 무엇이 문제인지 알 수 없다 | 400 `INVALID_INPUT` |
| 4 | 볼 수 있는 글이나 댓글인가 | 404. 없거나 비공개인 글은 `POST_NOT_FOUND`, 숨긴 글은 `POST_HIDDEN`(권리 침해면 `POST_HIDDEN_FOR_RIGHTS`), 거기 달린 댓글도 글과 같다. 없거나 지웠거나 숨긴 댓글은 `COMMENT_NOT_FOUND` |
| 5 | 내가 쓴 것이 아닌가 | 400 `INVALID_INPUT` |
| 6 | 처리하지 않은 내 신고가 이미 없나 | 바꾸지 않고 200 |
| 7 | 오늘 낸 신고가 20건이 안 되나 | 429 `RATE_LIMIT_EXCEEDED`. `Retry-After`는 다음 자정까지다 |

- **신고할 때의 글자를 함께 저장한다.** 신고한 뒤 쓴 사람이 고치거나 비공개로 바꾸면 판단할 근거가 없어진다. 글은 제목·링크·링크에서 읽은
  설명이고, 댓글은 본문이다. 유튜브에서 받은 제목과 설명은 저장하지 않는다([`YOUTUBE-DATA.md`](./YOUTUBE-DATA.md) §5-1). 사진은 주소만 남고
  파일을 따로 두지는 않는다. 쓴 사람이 댓글을 지우거나 사진을 빼면 파일도 지워질 수 있다.
- **같은 글은 처리될 때까지 한 번 신고한다.** 응답을 받지 못해 다시 보내도 한 건이라, 글 등록이 쓰는 `Idempotency-Key`를 받지 않는다. 처리된
  뒤에는 다시 신고할 수 있다. 신고를 취소하는 기능은 없다.
- **하루 한도는 신고 표에서 센다.** 공용 카운터를 쓰지 않는 이유는 [`TRAFFIC-MANAGEMENT.md`](./TRAFFIC-MANAGEMENT.md) §5-5에 있다.
- **누가 신고했는지는 쓴 사람에게 알리지 않는다.** 글과 댓글의 응답에는 신고가 있다는 것도 싣지 않는다.
- **내가 신고한 것은 따로 묻는다.** `GET /report/pending`이 처리하지 않은 내 신고의 글과 댓글 id를 최근 100개까지 준다. 화면이 "신고하기"를
  "신고함"으로 바꾸는 데 쓴다. 글 응답에 넣지 않은 것은 목록을 읽을 때마다 SQL이 늘기 때문이다.

### 5-5. 운영자가 신고를 볼 때

- **같은 글의 신고는 카드 하나로 묶는다.** 처리할 신고는 급한 것부터다. 불법촬영물 → 자살·자해 → 개인정보 노출과 내 권리 침해 → 나머지
  순서이고, 같으면 오래 기다린 것부터다. 카드에 든 신고 가운데 하나라도 급하면 그 카드가 앞에 온다. 처리한 신고는 최근에 처리한 것부터이고,
  다시 신고되면 처리할 때마다 카드가 하나씩 생긴다.
- **신고할 때와 지금의 글자를 함께 준다.** 신고할 때의 글자는 가장 최근 신고가 저장한 것이다. 화면은 둘을 견줘 그 뒤에 바뀌었는지 보일 수 있다.
- **다른 회원의 비공개 글은 신고할 때의 글자만 보인다.** 지금 글자와 쓴 사람의 닉네임을 비운다. 거기 달린 댓글도 같다. 관리자의 글 목록과 같은
  규칙이다.
- **회원 정보는 닉네임만 준다.** 탈퇴한 회원이면 비운다.
- **사진은 본문에서 떼어 주소로 따로 준다**(`imageUrls`). 화면이 바로 그리지 않고 눌러야 열리게 하려는 것이다. 불법촬영물은 보는 것도 처벌한다
  ([성폭력처벌법 제14조 제4항](https://www.law.go.kr/LSW/lsInfoR.do?lsiSeq=289993&efYd=20261002&chrClsCd=010202)). 다른 글자와 붙어 있는 주소는
  본문에 그대로 둔다. 떼면 운영자가 그 글자를 보지 못한다.
- **처리한 카드의 배지는 저장하지 않고 계산한다.** 숨겨서 닫은 신고라도 그 뒤 되돌렸으면 "다시 보이게 함", 지워졌으면 "숨긴 뒤 지워짐"이다.
- **신고 목록을 열 때마다 접속 기록에 남긴다**(`REPORT_VIEW`). 누가 무엇을 신고했는지 보이기 때문이다. 목록을 읽기 전에 따로 저장한다. 목록 조회는
  읽기 전용 트랜잭션이라 그 안에서 저장하면 오류 없이 빠진다(§10). 수만 세는 `GET /admin/report/count`는 남기지 않는다.

### 5-6. 신고를 닫는 결과

| 결과 | 뜻 | 무엇이 닫나 |
| --- | --- | --- |
| `HIDDEN` | 숨겼다 | 숨기기. 그 글이나 댓글의 처리하지 않은 신고를 모두 닫는다 |
| `DELETED` | 완전히 지웠다 | 완전히 지우기. 지금 걸린 숨김으로 닫은 신고의 결과도 이것으로 바꾼다 |
| `NO_VIOLATION` | 보고 그대로 두었다 | "문제없음"(`POST /admin/report/dismissal`) |
| `ALREADY_GONE` | 볼 때 이미 지워져 있었다 | "문제없음"과 같은 API |

- **결과는 서버가 정한다.** 화면이 보낸 값을 믿지 않고 닫는 순간의 상태를 본다. 지워졌으면 `ALREADY_GONE`, 숨겨져 있으면 `HIDDEN`, 아니면
  `NO_VIOLATION`이다. 다른 탭에서 방금 지운 글의 신고가 "문제없음"으로 남지 않는다.
- **화면에서 본 신고만 닫는다.** "문제없음"은 신고의 id를 받는다. 보는 동안 새로 온 신고는 남는다.
- **어느 숨김으로 닫혔는지는 시각으로 가린다.** 숨기면서 신고를 닫을 때 숨긴 때와 닫은 때를 같은 시각으로 적는다. 신고와 숨긴 기록을 잇는
  칸은 없다. 배지를 계산할 때와, 숨긴 것을 완전히 지우면서 결과를 고칠 때 이 시각을 쓴다.
- **쓴 사람이 먼저 지운 글의 신고는 저절로 닫히지 않는다.** 목록에 남아 있다가 운영자가 확인하면 닫힌다. 신고한 회원에게 답해야 하기
  때문이다. 지워진 글에 달려 있던 댓글의 신고도 같다.

### 5-7. 완전히 지우기

불법촬영물일 때만 쓴다. 숨기기만 하면 사진 파일이 저장소에 남는데, 불법촬영물은 가지고 있는 것도 처벌한다(§5-5의 조항). 그래서 쓴 사람이
스스로 지울 때보다 더 지운다. 지우는 순서는 함께 쓰고(`PostDeleteFlow`, `CommentDeleteFlow`) 아래만 다르다.

| | 쓴 사람이 지울 때 | 운영자가 완전히 지울 때 |
| --- | --- | --- |
| 그 댓글에 든 사진 파일 | 다른 댓글이나 프로필이 쓰면 남긴다 | 다른 곳이 써도 지운다. 쓰던 곳에는 깨진 사진이 보인다 |
| 답글이 있어 자리만 남은 댓글의 링크 카드 | DB에 남고 응답에는 싣지 않는다 | DB에서도 비운다 |
| 신고할 때 저장한 글자 | 보관 기간까지 남긴다 | 그 글이나 댓글의 것을 모두 비운다 |
| 처리하지 않은 신고 | 남아 있다 | `DELETED`로 닫는다 |
| 답을 기다리던 이의 | 남아 있다. 운영자가 확인하면 답 없이 닫힌다 | 답 없이 닫는다 |

- **글에 달린 댓글의 사진**은 쓴 사람이 지울 때처럼 다른 곳이 쓰면 남긴다. 댓글의 사진까지 문제면 그 댓글을 먼저 완전히 지운다. 글을 지우면
  댓글도 함께 사라져 따로 지울 수 없다.
- **링크 그림의 사본**([`OG-THUMBNAIL.md`](./OG-THUMBNAIL.md))은 누가 지우든 글과 함께 지워진다.
- **남는 것**: 신고한 회원이 적은 설명, 앞서 숨긴 기록, 관리자 기록. 백업과 전송망(CloudFront)에 남은 사본은 운영자가 따로 지운다(§7-2).
- 숨기지 않은 것도, 이미 숨긴 것도 지울 수 있다.

### 5-8. 결과를 알리는 알림

알림함(`domain/notification`)에만 넣는다. 휴대폰 알림이나 메일은 보내지 않는다.

| 종류 | 누가 받나 | 언제 | 글과 댓글의 id |
| --- | --- | --- | --- |
| `CONTENT_HIDDEN` | 쓴 회원 | 숨겼을 때. 숨긴 이유를 함께 싣는다 | 있다 |
| `CONTENT_RESTORED` | 쓴 회원 | 되돌렸을 때 | 있다 |
| `APPEAL_REJECTED` | 쓴 회원 | 이의에 그대로 두기로 답했을 때 | 있다 |
| `CONTENT_DELETED` | 쓴 회원 | 완전히 지웠을 때 | 없다 |
| `REPORT_NO_VIOLATION` | 신고한 회원 | 문제없다고 닫았을 때 | 있다 |
| `REPORT_RESTORED` | 숨겼다고 알린 회원 | 되돌렸을 때 | 있다 |
| `REPORT_HIDDEN` | 신고한 회원 | 숨겼을 때 | 없다 |
| `REPORT_DELETED` | 신고한 회원과, 숨겼다고 알린 회원 | 완전히 지웠을 때 | 없다 |
| `REPORT_ALREADY_GONE` | 신고한 회원 | 이미 지워진 것의 신고를 닫았을 때 | 없다 |

- **볼 수 없는 글의 id는 싣지 않는다.** 알림함은 볼 수 없는 글의 알림을 목록에서 뺀다. id를 그대로 실으면 신고한 회원이 답을 보지 못한다. 그래서 숨기거나
  지운 것의 답에는 id가 없고, id가 있는 종류도 저장할 때 받는 회원이 그 글을 볼 수 없으면 비운다. id가 없는 알림은 늘 목록과 숫자에 들어간다.
- **제목이 보이던 답은 사라질 수 있다.** 답을 받은 뒤 그 글이 비공개가 되거나 숨겨지거나 지워지면 알림함에서 빠진다. 댓글 알림과 같다.
- **`REPORT_RESTORED`는 볼 수 없으면 아예 보내지 않는다.** 그 사이 비공개로 바뀐 글이면 "다시 보이게 했다"는 말이 신고한 회원에게는 맞지 않는다.
- **숨긴 이유는 쓴 회원에게만 간다.** 신고한 회원의 알림에는 이유가 없다. `CONTENT_HIDDEN`이 아닌데 이유가 들어 있으면 DB의 제약이 막는다.
- **신고 하나에 답은 한 번이다.** 문제없다고 답한 회원에게는 나중에 숨겨도 다시 알리지 않는다. 숨겼다고 알린 뒤 되돌리거나 완전히 지울 때만 한 번 더 알린다.
  누가 이번 숨김으로 답을 받았는지는 시각으로 가린다(§5-6).
- **숨긴 댓글이 달렸다는 알림은 지운다.** 그대로 두면 그 알림에 원래 본문이 보인다. 되돌려도 다시 생기지 않는다. 그 댓글을 숨기거나 되돌렸다고 알린
  알림은 남긴다.
- **보내지 않는 회원**: 영구 삭제된 회원과 비밀번호를 공개한 데모 계정. 탈퇴를 신청하고 14일이 지나지 않은 회원에게는 보낸다. 마음을 바꿔 돌아오면
  볼 수 있어야 한다.
- **안 읽은 알림 목록**(`GET /notifications/summary`의 `unread`)에는 댓글과 답글만 싣는다. 화면에 나온 댓글을 읽음으로 바꾸는 데만 쓰는 칸이다. 종의
  숫자(`unseenCount`)는 모두 센다.

### 5-9. 이의(다시 봐 달라고 하기)

- **숨겨져 있는 동안 한 번이다.** 그래서 표를 따로 두지 않고 숨긴 기록에 함께 적는다. 되돌린 뒤 다시 숨기면 새 기록이 생겨 다시 보낼 수 있다. 응답을
  받지 못해 다시 보내면 처음 것이 남고 200으로 답한다.
- **보낼 수 없는 때**: 없는 글이나 지운 댓글이면 404, 숨겨져 있지 않거나 내가 쓴 것이 아니면 409 `CONTENT_NOT_HIDDEN`이다. 데모 계정이 쓴 것도 409다. 숨긴
  것을 그 계정에 알리지 않기 때문이다.
- **받아들이기는 되돌리기다.** 따로 답하는 API가 없다. 되돌리면 요청 목록에서 빠지고 쓴 회원에게 `CONTENT_RESTORED`가 간다.
- **그대로 두기에는 설명을 꼭 적는다**(`POST /admin/appeal/{hideId}/rejection`). 쓴 회원이 그대로 읽는다. 이미 답했거나 되돌렸으면 409
  `APPEAL_NOT_PENDING`이다.
- **대상이 지워졌으면 답 없이 닫고 알리지 않는다.** 쓴 회원이 스스로 지웠거나, 댓글이면 달려 있던 글이 지워진 것이다.
- **요청 목록**(`GET /admin/appeal`)은 오래 기다린 것부터다. 카드에 보이는 글자와 가리는 것은 신고 카드와 같다(§5-5). 신고할 때의 글자가 없으므로, 다른
  회원의 비공개 글이면 글자가 하나도 보이지 않는다. 이 목록도 열 때마다 접속 기록에 `REPORT_VIEW`로 남는다.
- **내 상태**(`GET /appeal`)는 숨겨져 있는 내 글과 댓글을 최근에 숨긴 것부터 100개까지 준다. 글과 댓글의 응답에 넣지 않은 것은 그 두 도메인이
  `domain/moderation`을 모르기 때문이다.

## 6. 데이터 모델

DDL은 `src/main/resources/db/migration/`에 있다. 열 파일 모두 칸과 표를 더하거나 제약을 넓히기만 해서, 이 기능을 모르는 옛 서버가 잠시
함께 돌아도 그대로 동작한다.

| 파일 | 하는 일 |
| --- | --- |
| [`V30__add_post_hidden_columns.sql`](../src/main/resources/db/migration/V30__add_post_hidden_columns.sql) | `posts`에 칸 2개를 더하고 통계를 새로 낸다(§10) |
| [`V31__add_comment_hidden_columns.sql`](../src/main/resources/db/migration/V31__add_comment_hidden_columns.sql) | `comments`에 같은 칸 2개를 더한다 |
| [`V32__create_content_hides.sql`](../src/main/resources/db/migration/V32__create_content_hides.sql) | 숨긴 기록 표 |
| [`V33__allow_content_hide_actions.sql`](../src/main/resources/db/migration/V33__allow_content_hide_actions.sql) | 관리자 기록에 숨김·되돌림과 댓글을 적을 수 있게 한다 |
| [`V34__create_content_reports.sql`](../src/main/resources/db/migration/V34__create_content_reports.sql) | 신고 표 |
| [`V35__allow_report_actions.sql`](../src/main/resources/db/migration/V35__allow_report_actions.sql) | 관리자 기록에 완전히 지움과 신고 닫음을 적을 수 있게 한다 |
| [`V36__allow_report_view_access.sql`](../src/main/resources/db/migration/V36__allow_report_view_access.sql) | 접속 기록에 신고 목록을 연 것을 적을 수 있게 한다 |
| [`V37__extend_notifications.sql`](../src/main/resources/db/migration/V37__extend_notifications.sql) | 알림의 종류 9개와 칸 2개를 더하고, 글과 댓글의 id를 비울 수 있게 한다 |
| [`V38__add_appeal_to_content_hides.sql`](../src/main/resources/db/migration/V38__add_appeal_to_content_hides.sql) | 숨긴 기록에 이의와 답을 적을 칸 4개를 더한다 |
| [`V39__allow_appeal_actions.sql`](../src/main/resources/db/migration/V39__allow_appeal_actions.sql) | 관리자 기록에 이의에 답한 것을 적을 수 있게 한다 |

| 칸 | 역할 | 비어 있으면 |
| --- | --- | --- |
| `posts`·`comments`의 `hidden_reason` | 숨긴 이유 | 숨기지 않았거나, 지워져 자리만 남은 댓글 |
| `posts`·`comments`의 `hidden_from_author` | 쓴 사람에게도 가리는지(데모 계정이 쓴 것) | 비지 않는다. 기본값은 `false`다 |
| `content_hides.target_type`·`target_id` | 글인지 댓글인지와 그 id. 외래 키가 없어 대상이 지워져도 남는다 | 비지 않는다 |
| `content_hides.author_id` | 쓴 회원 | 비지 않는다 |
| `content_hides.note` | 관리자만 보는 메모 | 적지 않았다 |
| `content_hides.restored_at` | 되돌린 때 | 되돌리지 않았다. 대상마다 이런 행은 하나다 |
| `content_hides.appeal_message`·`appealed_at` | 쓴 회원이 다시 봐 달라며 적은 까닭과 보낸 때 | 보내지 않았다. 둘은 함께 비거나 함께 찬다 |
| `content_hides.appeal_answered_at` | 그대로 두기로 답했거나 답 없이 닫은 때 | 답을 기다리는 중이거나, 되돌려서 닫혔다(`restored_at`이 찬다) |
| `content_hides.appeal_answer` | 그대로 두기로 한 까닭. 쓴 회원에게 보인다 | 대상이 지워져 답 없이 닫았다 |
| `content_reports.reporter_id`·`author_id` | 신고한 회원, 신고한 글이나 댓글을 쓴 회원 | 비지 않는다. 탈퇴해도 남는다 |
| `content_reports.target_type`·`target_id` | `content_hides`와 같다 | 비지 않는다 |
| `content_reports.detail` | 신고한 회원이 적은 설명 | 적지 않았다 |
| `content_reports.snapshot_title`·`snapshot_url`·`snapshot_content` | 신고할 때의 글자. 글은 제목·링크·설명, 댓글은 `snapshot_content`의 본문 | 셋이 모두 비었으면 신고한 지 90일이 지났거나 완전히 지운 것이다 |
| `content_reports.target_created_at` | 신고한 글이나 댓글을 쓴 때. 신고한 때는 `created_at`이다 | 비지 않는다 |
| `content_reports.resolved_at`·`resolution` | 처리한 때와 결과(§5-6) | 처리하지 않았다. 둘은 함께 비거나 함께 찬다 |
| `notifications.target_type` | 운영자가 처리한 것이 글인지 댓글인지. id가 없는 알림도 이 칸으로 문구를 고른다 | 댓글·답글 알림이다 |
| `notifications.hide_reason` | 숨긴 이유 | `CONTENT_HIDDEN`이 아니다 |
| `notifications.post_id`·`comment_id` | 누르면 열 글과 댓글(§5-8) | 볼 수 없는 것의 알림이다. 글에 대한 알림이면 `comment_id`만 빈다 |

개인정보로서 무엇을 얼마나 두는지는 [`DATA-PROTECTION.md`](./DATA-PROTECTION.md) §5-2에 있다.

## 7. 운영 파라미터

| 값 | 현재 | 위치 |
| --- | --- | --- |
| 신고 이유 | 9가지. 둘은 설명을 꼭 적는다 | `domain/moderation/ReportReason.kt`와 CHECK 제약(§8) |
| 급한 이유의 순서 | §5-5 | `domain/moderation/ContentReportRepository.kt`의 `URGENCY` |
| 신고할 때 적는 설명의 길이 | 500자 | `domain/moderation/ReportDTO.kt`, 칸 길이는 `V34` |
| 회원 한 명이 하루에 신고하는 수 | 20건. 한국 시각 자정부터 센다 | `domain/moderation/ReportService.kt:19` |
| 처리하지 않은 내 신고를 주는 수 | 최근 100개 | `domain/moderation/ReportService.kt:22` |
| 신고 목록과 요청 목록의 한 쪽 | 기본 10개, 최대 50개 | 기본값은 `domain/moderation/ReportAdminController.kt`와 `AppealAdminController.kt`, 최대는 `global/common/Paging.kt:10` |
| 한 번에 닫는 신고 | 100건 | `domain/moderation/ReportDTO.kt` |
| 숨긴 이유 | 7가지 | `domain/post/HideReason.kt`와 CHECK 제약 넷(§8) |
| 관리자 메모의 길이 | 500자 | `domain/moderation/ContentHideDTO.kt`, 칸 길이는 `V32` |
| 이의와 답의 길이 | 저마다 500자 | `domain/moderation/AppealDTO.kt`, 칸 길이는 `V38` |
| 이의 상태를 주는 수 | 최근에 숨긴 100개 | `domain/moderation/AppealService.kt:20` |
| 신고, 신고할 때의 글자, 숨긴 기록(이의 포함), 접속 기록, 알림을 두는 기간 | [`DATA-PROTECTION.md`](./DATA-PROTECTION.md) §7 | 같은 표 |
| 메신저 미리보기에 옛 내용이 남는 시간 | 최대 5분 | `domain/post/PostOGController.kt`. 메신저가 따로 저장해 둔 것은 더 오래간다 |
| 신고와 이의에 답하는 목표 | 14일 | 코드에 없다. 회원에게는 날짜를 약속하지 않는다 |
| 권리 침해 요청으로 숨긴 뒤 정하는 기한 | 30일 | 코드에 없다. 날짜가 다가와도 알려 주지 않으니 운영자가 챙긴다 |

### 7-1. 운영자가 지킬 것

- **주기**: 하루 한 번 신고 목록과 다시 봐 달라는 요청을 보고, 14일 안에 답하는 것을 목표로 한다. 새로 들어와도 메일이나 휴대폰 알림은 오지 않는다.
- **시작하는 때**: 신고하기와 운영 원칙을 회원에게 열기 전에는 회원의 글과 댓글을 숨기지 않는다. 읽어 볼 수 없던 기준으로 숨기게 된다.
- **숨기는 기준**: 원칙에 어긋난 것이 분명하거나, 그대로 두면 피해가 커질 때 숨긴다. 애매하면 숨기지 않는다.
- **불법촬영물**: 숨기지 않고 바로 완전히 지운다. 지우기 전에 적어 둘 것이 있으니 §7-2의 순서대로 한다.
- **자살을 부추기는 글**: 바로 숨기고 긴급구조 신고도 한다
  ([자살예방법 제19조의4](https://www.law.go.kr/LSW/lsInfoR.do?lsiSeq=279695&chrClsCd=010202&efYd=20261112)). 우리가 처리 결과를 제출해야 하는
  대상인지는 확인하지 못했다.
- **개인정보**: 먼저 숨기고 3일 안에 판단한다. 숨겨도 사진 파일은 주소를 아는 사람에게 열리므로, 남의 얼굴이나 전화번호가 찍힌 사진이면 파일도
  지운다(§7-2). 그 댓글을 나중에 되돌리려면 쓴 사람이 사진을 뺀 뒤에 한다. 그대로 되돌리면 깨진 사진이 보이고, 매일 도는 백업도 없는 사진을
  찾다가 실패한다.
- **권리 침해**: 먼저 숨기고 30일 안에 다시 보이게 할지 정한다. 저작권을 침해했다는 요청도 같다. 요청서를 글쓴이에게 전달하는
  [저작권법 제103조](https://www.law.go.kr/LSW/lsInfoR.do?lsiSeq=285693&efYd=20261029&chrClsCd=010202)의 절차는 하지 않으므로, 그 절차를 지킨
  사업자가 받는 책임 면제는 기대하지 않는다.
- **힘들다는 글**: 숨기지 않는다. 그 글에 운영자 계정으로 댓글을 달아 자살예방 상담전화 109를 안내한다.
- **도움받을 바깥 기관**: 안내할 전화와 신고 창구는 회원 사이트의 [운영 원칙](https://linksphere.click/guidelines) "도움받을 수 있는 곳"에 있다. 신고를 열기
  전까지는 이 화면으로 가는 메뉴가 없다.
- **운영자나 봇의 글**: 원칙에 어긋난 것이 분명하면 스스로 숨기고, 애매하면 숨기지 않고 다른 한 사람의 의견을 듣는다.
- **되돌리는 기준**: 잘못 숨긴 것을 알면 바로 되돌린다. 쓴 사람이 문제를 고쳤으면 다시 보고 되돌린다. 고쳤다고 저절로 풀리지 않는다.
- **이의에 답하기**: 운영자가 한 명이라 숨긴 사람이 처음부터 다시 본다. 잘못 숨겼으면 바로 되돌리고, 그대로 두면
  원칙의 어느 부분에 어긋나는지 적는다. 그 설명은 쓴 회원에게 그대로 보이니, 누가 신고했는지 짐작할 수 있는 말은 적지 않는다.
- **운영 원칙을 바꿀 때**: 7일 전에 회원 사이트의 "새로운 기능"으로 알린다. 회원에게 불리한 변경이면 30일 전에 알림함이나 이메일로 한 사람씩
  알린다([모바일게임 표준약관 제4조 제2항](https://www.ftc.go.kr/www/downloadBbsFile.do?atchmnflNo=14860), 참고 기준). 한 사람씩 보내는 기능은 없어 그때 따로
  만든다.
- **서버를 옛 버전으로 되돌리지 않기**: 숨긴 것이 하나라도 있으면, 이 기능이 없는 버전으로 되돌리지 않는다. 옛 서버는 숨김 칸을 몰라 숨긴
  글과 댓글을 모두에게 보인다. 문제가 생기면 고쳐서 다시 낸다.
  알림도 같다. 여기 적은 알림(§5-8)을 하나라도 보낸 뒤에 그 종류를 모르는 버전으로 되돌리면, 받은 회원의 알림함이 오류로 열리지 않는다.
- **회원 사이트를 옛 버전으로 되돌리지 않기**: 이 알림을 보일 줄 모르는 화면으로 되돌리면, 받은 회원의 알림함이 열리지 않는다. 그 화면이 나가기 전에는
  숨기거나 신고를 닫지 않는 것도 같은 이유다.

### 7-2. 사진 파일까지 지우는 순서

불법촬영물을 완전히 지우거나, 숨긴 댓글에서 개인정보가 찍힌 사진을 지울 때다. 쓴 사람이 그 사이 댓글을 지웠거나 사진을 뺐어도 한다. 파일이 백업에는
남아 있을 수 있다. 1번을 먼저 한다. 완전히 지우거나 신고한 지 90일이 지나면 사진의 주소가 함께 사라져, 어느 파일을 지울지 알 수 없다.

1. **사진의 이름을 적어 둔다.** 신고 목록 응답에 글자가 두 벌 있다. 신고할 때의 것(`reportedContent`)과 지금 것(`target.content`)의 `imageUrls`를 모두 보고,
   주소의 끝부분을 적는다.
   - `…/uploads/<id>.webp`면 `<id>`를 적는다. 뒤에 `_800`이나 `_160`이 붙어 있으면 뺀다.
   - `…/comments/<파일>`이면(2026-12-16 전에 올린 사진) `<파일>`을 적는다.
   - `…/render/image/public/comments/<파일>?…`로 적힌 옛 사진과 다른 글자와 붙어 있는 주소는 `imageUrls`에 없고 본문(`text`)에 그대로 있다. 글이면
     링크(`url`)가 사진의 주소일 수도 있다.
   - 글을 완전히 지울 때는 글의 id도 적는다. 링크 그림의 사본이 `og-thumbnails/<글 id>-…`라는 이름으로 있다.
2. **지운다.**
   - 불법촬영물이면 완전히 지운다(`DELETE /admin/comment/{id}`, `DELETE /admin/post/{id}`). 지금 댓글에 든 사진 파일은 서버가 함께 지운다.
   - 개인정보가 찍힌 사진이면 댓글을 숨긴다. 숨기기는 파일을 지우지 않는다.
   - 적어 둔 파일이 저장소에 남아 있으면 직접 지운다. 서버가 파일을 지우지 못해도 응답은 성공이고 로그에만 남으니, 완전히 지운 뒤에도 본다.
     AWS 콘솔의 S3에서 회원 사이트 버킷(`link-sphere-fe-bucket`)의 `uploads/<id>.webp`, `uploads/<id>_800.webp`, `uploads/<id>_160.webp` 셋이고, 글을 완전히
     지웠으면 `og-thumbnails/<글 id>-…`도 본다. 옛 사진은 Supabase 대시보드 Storage의 `comments` 버킷에 있는 `<파일>` 하나다.
3. **다른 곳이 쓰는지 찾는다.** 남의 사진 주소를 붙여 넣은 댓글이나 프로필이 있으면 깨진 사진이 보이고, 매일 도는 백업이 그 파일을 받지 못해
   실패한다. 읽기 전용 계정으로 찾는다([`DEPLOY.md`](./DEPLOY.md) 12장). `<id>`는 두 군데이고, 옛 사진이면 `<파일>`을 넣는다.

   ```bash
   /opt/homebrew/opt/libpq/bin/psql "service=linksphere-ro" -c "select 'comment' as kind, id from comments where hidden_reason is null and content like '%<id>%' union all select 'member', id from members where image like '%<id>%'"
   ```

   `comment`가 나오면 그 댓글을 신고해 숨긴다. 파일은 앞에서 지웠으므로 불법촬영물이어도 숨기면 된다. `member`가 나오면 Supabase SQL
   Editor에서 그 회원의 사진 칸을 비운다.

   ```sql
   update public.members set image = null where id = '<회원 id>';
   ```

4. **백업에서 지운다.** 백업 버킷은 지운 파일도 이전 버전으로 남기므로, 버전까지 하나씩 지운다. AWS 콘솔의 CloudShell에서 한 줄씩 실행한다. 옛 사진이면
   첫 줄을 `KEY='storage/comments/<파일>'`로 바꾼다.

   ```bash
   KEY='storage/uploads/<id>.webp'
   aws s3api list-object-versions --bucket link-sphere-db-backup --prefix "$KEY" --query '[Versions,DeleteMarkers][].[VersionId]' --output text | while read -r v; do aws s3api delete-object --bucket link-sphere-db-backup --key "$KEY" --version-id "$v"; done
   aws s3api list-object-versions --bucket link-sphere-db-backup --prefix "$KEY" --query '[Versions,DeleteMarkers][].[VersionId]' --output text
   ```

   마지막 줄이 아무것도 내지 않으면 끝이다. 첫 줄의 이름이 백업에 없어도 아무것도 내지 않으니, 이름을 틀리게 적지 않았는지 본다. 버전 번호를 뽑는
   식은 시험 자료로 확인했고, 명령 전체를 백업 버킷에 실행해 본 적은 없다(2026-12-28).
5. **전송망에 남은 사본을 지운다.** 파일을 지워도 전송망(CloudFront)이 저장해 둔 사본은 열린다. 댓글의 사진은 최대 하루, 링크 그림의 사본은 최대
   1년이다. CloudFront 콘솔에서 도메인이 `linksphere.click`인 배포를 골라 Invalidations에 아래를 넣는다. 별표가 있어 이름이 그렇게 시작하는 파일이 모두
   지워진다([AWS 문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/invalidation-specifying-objects.html)).
   - 댓글의 사진: `/uploads/<id>*`
   - 완전히 지운 글: `/og-thumbnails/<글 id>*`

   옛 사진(Supabase)이 전송망에 얼마나 남는지는 확인하지 않았다.

그래도 남는 것이 있다.

| 남는 곳 | 언제까지 |
| --- | --- |
| 이미 본 사람의 브라우저 | 최대 1년 |
| DB 덤프에 든 글자 | 최대 약 60일([`DEPLOY.md`](./DEPLOY.md) 13장의 보관 기간) |
| 올릴 때 거친 비공개 격리 버킷 | 올린 지 하루 |

## 8. 코드 지도와 자주 하는 수정

경로는 `src/main/kotlin/com/example/linksphere/` 기준이다.

| 단계 | 파일 |
| --- | --- |
| 신고를 받고, 확인하고, 저장하는 순서 | `domain/moderation/ReportController.kt`, `ReportService.kt` |
| 신고 목록, 배지, "문제없음" | `domain/moderation/ReportAdminController.kt`, `ReportAdminService.kt` |
| 신고를 묶고 줄 세우고 닫는 쿼리 | `domain/moderation/ContentReportRepository.kt` |
| 카드에 보일 글과 댓글의 지금 모습 | `domain/moderation/ModerationTargetAssembler.kt` |
| 숨기기·되돌리기·완전히 지우기 요청을 받는 곳 | `domain/moderation/ContentHideAdminController.kt` |
| 잠그고, 칸을 바꾸고, 기록을 남기고, 신고를 닫는 순서 | `domain/moderation/ContentHideService.kt` |
| 이의를 받고, 요청 목록을 주고, 답하는 곳 | `domain/moderation/AppealController.kt`, `AppealAdminController.kt`, `AppealService.kt` |
| 알림을 저장하고 볼 수 없는 글의 id를 비우는 곳 | `domain/notification/NotificationService.kt`의 `recordModeration` |
| 알림의 종류와, 종류마다 글을 여는지 | `domain/notification/TableNotification.kt`의 `NotificationType` |
| 신고를 닫은 결과와 알림의 종류를 잇는 곳 | `domain/moderation/ReportResolution.kt` |
| 대상마다 거는 잠금 | `domain/moderation/ModerationTargetLock.kt` |
| 글과 댓글을 읽고 바꾸고 지우는 곳 | `domain/post/PostModerationService.kt`, `domain/comment/CommentModerationService.kt` |
| 지우는 순서(쓴 사람의 삭제와 함께 씀) | `domain/post/PostDeleteFlow.kt`, `domain/comment/CommentDeleteFlow.kt` |
| 댓글의 사진 파일을 지울지 정하는 곳 | `domain/comment/CommentImageService.kt` |
| 글을 볼 수 있는지 | `domain/post/PostVisibility.kt` |
| 숨긴 댓글에서 비우는 칸 | `domain/comment/CommentService.kt`의 `toResponse` |
| 신고 이유, 숨긴 이유 | `domain/moderation/ReportReason.kt`, `domain/post/HideReason.kt` |
| 숨긴 글을 열 때의 오류 | `global/exception/PostHiddenException.kt` |
| 보관 기간이 지난 것을 지우는 잡 | `domain/purge/AccountPurgeJobHandler.kt` |

| 이렇게 고치려면 | 할 일 | 재배포 |
| --- | --- | --- |
| 신고 이유를 더한다 | `ReportReason`에 값을 더하고, 새 번호의 SQL로 `content_reports_reason_check`를 넓힌다. 다르면 `DBCatalogRulesIntegrationTest`가 실패한다. 먼저 볼 이유면 `ContentReportRepository`의 `URGENCY`에도 넣는다. 화면에 보이는 이름과 설명은 회원 사이트와 관리자 사이트에도 더한다 | 예 |
| 숨긴 이유를 더한다 | `HideReason`에 값을 더하고, 새 번호의 SQL로 CHECK 제약 넷(`posts_hidden_reason_check`, `comments_hidden_reason_check`, `content_hides_reason_check`, `notifications_hide_reason_check`)을 넓힌다. 다르면 `DBCatalogRulesIntegrationTest`가 실패한다. 화면에 보이는 이름은 회원 사이트와 관리자 사이트에도 더한다 | 예 |
| 알림의 종류를 더한다 | 회원 사이트가 그 종류를 보일 수 있게 먼저 배포한다. 모르는 종류가 하나라도 섞이면 알림함 전체가 열리지 않는다. 그다음 `NotificationType`에 값을 더하고(20자 이내, 볼 수 없는 것의 알림이면 `opensTarget`을 끈다), 새 번호의 SQL로 `notifications_type_check`를 넓힌다. 다르면 `DBCatalogRulesIntegrationTest`가 실패한다 | 예 |
| 신고 카드에 칸을 더한다 | `ModerationTargetAssembler`나 `ReportAdminService`와 DTO를 고친다. 다른 회원의 비공개 글일 때 비울지 정하고 `ReportAdminIntegrationTest`에 더한다. 카드마다 따로 읽지 않고 id를 모아 한 번에 읽는다(`QueryCountBaselineIntegrationTest`가 SQL 수를 고정한다) | 예 |
| 하루 신고 한도나 보관 기간을 바꾼다 | §7이 가리키는 상수를 고친다. 보관 기간은 [`DATA-PROTECTION.md`](./DATA-PROTECTION.md) §5-2·§7과, 회원에게 보일 운영 원칙의 글도 함께 고친다 | 예 |
| 글을 읽는 조회를 새로 만든다 | 목록은 `PostVisibility`의 조건 상수나 `visiblePredicate`를, 글 하나는 `requireVisible`을 쓴다. `HiddenPostVisibilityIntegrationTest`에 그 조회를 더한다 | 예 |
| 댓글 응답에 칸을 더한다 | `toResponse`에서 숨긴 댓글일 때 비울지 정하고, `HiddenCommentIntegrationTest`에 그 칸을 더한다 | 예 |
| 언제 무엇을 신고하고 숨겼는지 본다 | 읽기 전용 계정으로 `content_reports`·`content_hides`·`admin_actions`를 조회한다([`DEPLOY.md`](./DEPLOY.md) 12장) | 아니요 |

## 9. 검증 결과

- **숨기기의 자동 테스트**(`src/test/kotlin/com/example/linksphere/domain/moderation/`): 다른 회원·로그인하지 않은 사람·쓴 사람·데모 계정으로 글이 나올
  수 있는 곳을 하나씩 부르는 `HiddenPostVisibilityIntegrationTest`, 숨긴 댓글에서 비우는 칸을 모두 보는 `HiddenCommentIntegrationTest`, 기록과
  되풀이를 보는 `ContentHideIntegrationTest`, 권한을 보는 `ContentHideAdminSecurityTest`.
- **신고의 자동 테스트**(같은 폴더): 무엇이 저장되고 언제 막히는지 보는 `ReportIntegrationTest`, 카드에 무엇이 보이고 어떤 결과로 닫히는지 보는
  `ReportAdminIntegrationTest`, 완전히 지운 뒤 무엇이 남는지 보는 `ContentDeleteIntegrationTest`, 권한과 오류 code를 보는 `ReportSecurityTest`. 접속 기록은
  `domain/admin/AdminAccessLogIntegrationTest`가 본다.
- **알림과 이의의 자동 테스트**(같은 폴더): 누가 어떤 알림을 몇 번 받고 무엇이 비어 있는지 보는 `ModerationNotificationIntegrationTest`, 이의를 보내고 답하고
  닫히는 경우를 보는 `AppealIntegrationTest`, 권한과 오류 code를 보는 `AppealSecurityTest`. 댓글·답글 알림은 `domain/notification/NotificationIntegrationTest`가
  본다.
- **겹친 요청**은 `ContentHideConcurrencyIntegrationTest`가 본다. 숨기는 사이 신고, 신고하는 사이 숨기기, 같은 신고 두 번, 두 탭에서 숨기기와 "문제없음"을
  함께 누르기, 댓글을 숨기는 사이 글 삭제, 두 탭에서 되돌리기와 "그대로 두기"를 함께 누르기, 같은 이의 두 번이 들어 있다.
- **일부러 깨기 — 숨기기**(2026-12-27 ~ 28): 막는 코드를 하나씩 없애 테스트가 실패하는지 보았다. 볼 수 있는 조건, 비공개를 먼저 보는 순서, 댓글의
  읽기만 하는 칸, 다시 숨길 때 덮어쓰지 않기, 데모 계정 가리기, 대상마다 거는 잠금은 모두 잡혔다. 잡히지 않은 것은 두 가지다. 글의 읽기만 하는
  칸은 바뀐 칸만 저장하는 설정(`@DynamicUpdate`)이 한 번 더 막고 있다. 댓글을 숨길 때 글부터 붙잡는 순서는 글 삭제와 서로 기다리는 일을 미리
  막는 것이라, 지금은 없애도 결과가 같다.
- **일부러 깨기 — 신고와 완전히 지우기**(2026-12-28 ~ 29): 44가지를 하나씩 깨 보았고 모두 잡혔다. 신고 확인 순서의 일곱 단계, 자정의 경계,
  유튜브 글의 사본, 비공개 글 가리기, 카드에 보이는 때와 설명, 댓글에서 사진을 떼는 기준, 급한 순서, 배지, 닫는 결과, 잠금, 완전히 지울 때 비우는
  것, 보관 기간이 들어 있다.
- **일부러 깨기 — 알림과 이의**(2026-12-29): 37가지 가운데 36가지가 잡혔다. 받는 사람, 볼 수 없는 글의 id 비우기, 이유가 신고한 회원에게 가지 않기,
  다시 숨겼다가 되돌릴 때 앞선 신고자 빼기, 이의 한 번 제한, 데모 계정, 지워진 대상의 요청, 권한, 접속 기록이 들어 있다. 잡히지 않은 하나는
  "그대로 두기"가 대상을 잠그는 줄이다. 답을 저장하는 UPDATE가 아직 답하지 않은 줄만 바꾸므로 잠금이 없어도 되돌리기와 겹치지 않는다.
- **목록의 속도**: 글 목록은 조건이 늘어도 SQL 수가 그대로다. 신고 목록은 카드가 몇 개든 처리할 신고 9번, 처리한 신고 10번이고, 요청 목록은 7번이다
  (`QueryCountBaselineIntegrationTest`). 최신순 피드는 여전히 정렬 키 색인의 순서대로 읽을 수 있는 모양이다(`CursorPaginationIntegrationTest`).
  Postgres가 실제로 그 길을 고르는지는 통계에 달려 있어 테스트로는 알 수 없다(§10).
- **백업이 숨긴 댓글의 사진을 찾지 않는지**: 워크플로에 적힌 조회를 임시 Postgres에서 그대로 돌려, 보이는 댓글과 프로필의 사진만 나오는 것을
  보았다(2026-12-28).

## 10. 시행착오

- **새 칸 때문에 목록이 표 전체를 읽었다.** `hidden_reason IS NULL` 조건을 더하자 최신순 피드가 색인을 쓰는지 보는 테스트가 실패했다. 새 칸은
  값의 분포를 적어 둔 통계가 없어, Postgres가 조건에 맞는 글을 2개로 어림했다. 그러면 색인을 따라 앞에서 11개를 읽는 것보다 표를 다 읽고
  정렬하는 쪽이 싸 보인다. 운영 DB에서 통계가 없는 조건으로 실행 계획을 물어도 같은 쪽으로 바뀌었다. 글 503개를 넣은 임시 DB로 재니 통계를
  내기 전 0.095ms, 낸 뒤 0.012ms였다. 지금 크기에서는 느낄 수 없는 차이지만, 자동으로 통계를 낼 때까지 얼마나 걸릴지 모르고 글이 늘수록
  커져 `V30`이 칸을 더한 뒤 바로 통계를 낸다. 실패했던 테스트는 정렬을 꺼 두고 색인 순서로 읽을 수 있는지만 보게 고쳤다. 그래서 통계를
  빠뜨린 것은 이제 테스트가 잡지 못한다. 다음에 SQL 파일을 쓸 때 볼 규칙은 [`DEPLOY.md`](./DEPLOY.md) 16장에 적었다.
- **댓글의 읽기만 하는 칸을 지키는 테스트가 처음에는 없는 것과 같았다.** 읽기 전용 설정을 없애도 테스트가 통과했다. 잠그고 읽는 경로만
  보고 있었기 때문이다. 잠그지 않고 읽었다가 나중에 저장하는 경우를 더해 잡게 했다.
- **대상마다 거는 잠금이 지금은 없어도 된다고 잘못 적었다.** 잠금을 없애도 테스트가 모두 통과해서 그렇게 여겼는데, 숨기기끼리 겹치는 경우만
  보고 있었다. 숨기기와 되돌리기가 겹치면 잠금 없이는 뒤에 온 요청이 아무것도 바꾸지 않고 성공으로 끝난다. 코드 검토에서 알게 되어 그 경우를
  보는 테스트를 더했다.
- **접속 기록은 넣는 자리에 따라 조용히 빠진다.** 신고 목록 조회는 읽기 전용 트랜잭션이다. 기록을 그 안에서 저장하게 바꿔 보니 오류 없이 한 줄도
  남지 않았다. 그래서 컨트롤러가 목록보다 먼저 따로 부른다.
- **사본의 주소로 붙여 넣은 사진을 완전히 지우기가 빠뜨렸다.** 사진은 원본과 크기별 사본 둘로 저장되고, 화면의 "이미지 주소 복사"는 사본의
  주소(`<id>_800.webp`)를 준다. 지울 사진을 원본 주소로만 찾아서, 사본 주소만 든 댓글을 완전히 지워도 파일이 남았다. 구현을 다시 읽다가 알게
  되어 사본의 주소에서도 id를 찾게 고쳤다. 같은 파일이 열리는 `www`를 붙인 주소도 빠뜨렸는데, 이것은 코드 검토에서 알게 되어 고쳤다.
- **신고 카드가 운영자에게 보여야 할 글자를 지웠다.** 우리 사진의 주소가 들어 있기만 하면 띄어쓰기까지의 글자를 통째로 사진으로 보고 본문에서
  뺐다. 그래서 사진 주소에 붙여 쓴 글자와, 우리 사진의 주소를 뒤에 단 다른 사이트의 주소(`https://…/login?next=<우리 사진의 주소>`)가 카드에 보이지
  않았다. 코드 검토에서 알게 되어, 사진 하나의 주소와 글자까지 같을 때만 떼게 고쳤다.

## 11. 남은 것

- **같은 계획의 다음 PR**: 회원 사이트의 숨긴 글 화면·알림·이의, 관리자 화면, 회원 사이트의 신고하기. 그 화면들이 나오기 전에는 신고하고 숨기는
  길이 API뿐이다.
- **드물게 처리가 실패할 수 있다.** 댓글의 신고를 "문제없음"으로 닫거나 이의에 답하는 바로 그 순간에 쓴 사람이 댓글을 지우면, 없는 댓글을 가리키는 알림을
  저장하려다 409로 끝난다. 하던 처리는 모두 취소되므로 다시 누르면 된다. 코드를 읽고 안 것이고 재현하지는 않았다.
- **남의 비공개 글이 있다는 것**을 그 글의 id를 아는 사람은 알 수 있다. `POST /appeal`이 없는 글에는 404, 남의 글에는 409로 답한다. id는 짐작할 수 없는
  값이고 제목이나 내용은 나가지 않는다.
- **"문제없음"으로 답한 댓글을 나중에 숨겨도** 신고한 회원의 알림함에는 그 답이 남는다. 글은 숨기면 볼 수 없는 글이 되어 답도 빠지지만, 댓글은 자리가 남아
  글을 볼 수 있기 때문이다.
- **사진은 주소를 아는 사람에게 열린다.** 숨기기는 파일을 지우지 않는다.
- **이미 열어 둔 화면**에는 새로고침할 때까지 보인다. 북마크 폴더 옆의 수도 줄지 않는다. 비공개로 바꾼 글과 같다.
- **신고를 되풀이하는 회원을 막는 기능**은 없다. 하루 한도만 있다.
- **신고 기록이 지워진 뒤**(1년)에는 숨긴 댓글을 신고 목록에서 찾을 수 없다. 숨긴 것만 모아 보는 화면을 만들 때 함께 푼다.

## 12. 용어 사전

- **신고**: 회원이 문제 있는 글이나 댓글을 운영자에게 알리는 것.
- **신고할 때의 글자**: 신고를 저장할 때 함께 베껴 두는 글의 제목·링크·설명이나 댓글의 본문. 코드에서는 snapshot이다.
- **카드**: 신고 목록의 한 칸. 같은 글이나 댓글의 신고를 묶은 것이다.
- **문제없음**: 운영자가 신고를 보고, 글이나 댓글을 그대로 둔 채 신고만 닫는 것. 코드에서는 dismiss다.
- **숨김**: 운영자가 글이나 댓글을 다른 사람에게 보이지 않게 하는 것. 지우지 않아 되돌릴 수 있다. 글쓴이가 스스로 고르는 "나만
  보기"(비공개)와 다르다.
- **완전히 지우기**: 운영자가 불법촬영물이 든 글이나 댓글을 사진 파일까지 없애는 것. 되돌릴 수 없다.
- **이의(다시 봐 달라고 하기)**: 숨긴 글이나 댓글을 쓴 사람이, 잘못 숨겼으니 다시 판단해 달라고 하는 것. 코드에서는 appeal이다.
- **그대로 두기**: 이의를 다시 보고, 숨긴 채로 두기로 답하는 것. 코드에서는 reject다.
- **운영 원칙**: 어떤 글과 댓글을 숨기는지, 숨겨졌을 때 어떻게 하는지 회원에게 미리 알리는 글.
- **자리만 남은 댓글**: 답글이 있어서 지워도 행을 남기고 본문만 가린 댓글. 코드의 주석에서는 톰스톤이라고도 부른다.
- **데모 계정**: README에 비밀번호를 공개한 계정. 역할은 `DEMO`이고 `sharedCredentials`가 켜져 있다.

## 13. 관련 문서

- [`docs/plans/2026-12-26-report-and-hide.md`](./plans/2026-12-26-report-and-hide.md) — 신고와 숨기기 전체 계획과 결과
- [`BE-ARCHITECTURE.md`](./BE-ARCHITECTURE.md) §5 역할·권한, §7-10 비공개 글과 숨긴 글
- [`DATA-PROTECTION.md`](./DATA-PROTECTION.md) §5-2 보관 기간, [`ACCOUNT-DELETION.md`](./ACCOUNT-DELETION.md) §8 탈퇴하면 지우는 것
- [`TRAFFIC-MANAGEMENT.md`](./TRAFFIC-MANAGEMENT.md) §5-5 신고 한도, [`PAGINATION.md`](./PAGINATION.md) §5.1 쪽 번호로 읽는 신고 목록과 요청 목록
- [`YOUTUBE-DATA.md`](./YOUTUBE-DATA.md) §5-1 유튜브에서 받은 값을 남기지 않는 이유, [`DEPLOY.md`](./DEPLOY.md) 13장 백업과 15장 사진의 저장
