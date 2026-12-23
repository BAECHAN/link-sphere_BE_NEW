# API가 멈추면 15분 안에 메일로 알리는 알람 더하기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #335 · 2026-12-23 대조 · 이탈 2 · 미구현 0 — 알람은 infra #66으로 병합·배포했고(운영 OK, 서울 ALARM, 드리프트 0), 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(승인됨): infra README는 "CloudWatch 알람 4개 → 5개"로 고치지 않고 같은 표에 새 행을 더했다. 그 줄은 기존 리소스를 가져온(편입) 목록인데 새 알람은 스택이 처음 만든 것이라서다(질문 카드, 대화 12-23)
- 이탈(절차): 메일 시험을 배포 확인 직후 묻지 않고 BE 문서 작업으로 넘어갔다. 대조에서 짚혀 BE PR 전에 물었고, 사용자가 생략을 골랐다. 문서에 "2026-11-02 시험으로 갈음"으로 적었다
- 계획 정정: "알람 9개가 된다"는 틀린 계산이었다. 운영과 서울에 하나씩 생겨 8개에서 10개가 된다(CloudWatch 무료 10개에 딱 맞고, 리전 합산 여부는 확인하지 않았다). 알람을 더 만들 때는 이슈 61 ②(서울 알람 빼기)를 다시 따진다
- 계획에 없던 변경(보강): `docs/TRAFFIC-MANAGEMENT.md` 8-2 "멈춤 알람"에 근거와 확인한 것·못 한 것도 적었다
- 계획에 없던 변경(보강): 문서 동기화 — `DEPLOY.md`·`TRAFFIC-MANAGEMENT.md`의 마지막 검토 줄

<!-- plan-result:end -->

> 5분마다 API를 깨우는 신호가 있는데도 15분 동안 API가 한 번도 실행되지 않으면 메일을 보내는 무료 알람 하나를 더한다. infra PR 1개, BE 문서 PR 1개다(infra 이슈 61번의 ①만 한다).

## Context

### 왜 필요한가

- AWS가 앱의 스냅샷을 다시 만들다 앱이 시작에 실패하면 함수가 멈춤(Inactive) 상태가 될 수 있다(BE `docs/DEPLOY.md` 4-1 "알아채는 길"의 앞 인용, [SnapStart 문서](https://docs.aws.amazon.com/lambda/latest/dg/snapstart-activate.html)). 이때 API 전체가 멈춘다.
- 지금 알람 4개는 이 상태를 못 잡을 가능성이 크다.
  - `link-sphere-api-errors`는 `Errors`를 센다. _"요청 거절과 그 밖의 호출 오류는 Invocations에도 Errors에도 세지 않는다"_ (번역, [Lambda 지표 문서](https://docs.aws.amazon.com/lambda/latest/dg/monitoring-metrics-types.html)).
  - `link-sphere-api-app-5xx`는 앱 로그를 센다. 앱이 못 뜨면 로그가 없다.
  - 요청 수 기반 알람은 사람이 접속해야 울린다. 운영 사용자는 본인뿐이다.
- 지금 알아채는 길은 FE 업타임 검사(`uptime-check.yml`)뿐인데, 실제 실행 간격이 4~10시간이었다(12-21 ~ 12-22 실행 8번 기준).

### 바꾼 뒤

```mermaid
flowchart LR
  R["EventBridge 깨우기 신호<br/>5분마다 (lib/baseline-stack.ts WarmupRule)"] --> F["API 함수 prod"]
  F -->|"실행되면"| M["Invocations +1"]
  F -->|"멈춤: 호출 오류"| X["Invocations 기록 안 됨"]
  M --> A{"새 알람<br/>15분 동안 합계 < 1<br/>또는 기록 없음"}
  X --> A
  A -->|"ALARM"| S["SNS link-sphere-alerts → 메일"]
```

- 근거: _"호출 요청이 거절되거나 그 밖의 호출 오류로 끝나면 Invocations는 기록되지 않는다"_ (번역, [Lambda 지표 문서](https://docs.aws.amazon.com/lambda/latest/dg/monitoring-metrics-types.html)). 누락 데이터를 `breaching`으로 두면 _"누락된 데이터 점을 나쁜 것, 임계값을 넘은 것으로 본다"_ (번역, [CloudWatch 누락 데이터 문서](https://docs.aws.amazon.com/AmazonCloudWatch/latest/monitoring/alarms-and-missing-data.html)).
- 지표가 0으로 기록되든 아예 없든 둘 다 울린다(합계 < 1 또는 누락 → breaching).

## 대화와 달라진 점

- 지켜볼 숫자를 `AsyncEventsDropped`(버려진 호출 수)에서 `Invocations`(실행 횟수)가 끊기는 것으로 바꿨다. 앞의 숫자는 멈춤 상태를 세는지 문서에 없었다. 질문 카드 `달라진 점`에서 "실행 끊김으로 바꾸기 (추천)"를 받았다(대화 12-23).

## 판단이 필요했던 항목

**사용자가 정한 것(2026-12-23)**

| 항목 | 결정 | 기각한 대안 |
| --- | --- | --- |
| 이슈 61 ① 새 알람 | 깨우기 신호 기반 알람 하나. 돈 드는 것은 하지 않는다 | `Url5xxCount`·CloudFront 5xx(사람이 접속해야 울림), Route 53 상태 검사·Synthetics(돈이 들고 업타임 검사를 하나 더 두는 것) |
| 지켜볼 숫자 | `Invocations`가 15분 동안 끊기면 | `AsyncEventsDropped`: 멈춤 상태를 세는지 문서에 없고 늦게 울릴 수 있다 |
| 이슈 61 ②·③ | 하지 않는다(시험 알람 4개 그대로, 모니터링 도구 안 들임) | — |

**Claude가 정한 것**

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 알람 이름 | `link-sphere-api-no-invocations` | 기존 `link-sphere-api-<무엇>` 형식. 비슷한 이름 확인: `-errors`·`-throttles`·`-app-5xx`와 겹쳐 읽히지 않는다 |
| 지표 범위 | `FunctionName=link-sphere-api`(모든 버전 합계) | 기존 알람과 같다. `Resource=link-sphere-api:prod`가 더 정확하지만 별칭 단위 지표가 실제로 나오는지 확인하지 않았다. 멈춘 동안 다른 버전이 실행되는 경우는 BE 배포 검증뿐이라 드물다 |
| 기준 | 5분 칸 3개 연속(`evaluationPeriods: 3`, `datapointsToAlarm: 3`), 합계 < 1, `treatMissingData: breaching` | 5분 칸 하나면 신호 시각이 칸 경계에 걸리거나 지표가 늦게 올 때 오경보가 날 수 있다. Lambda 문서: 지표는 _"호출 시간에 따라 수 분 뒤에 나올 수 있다"_ (번역, [지표 보기 문서](https://docs.aws.amazon.com/lambda/latest/dg/monitoring-metrics-view.html)) |
| 코드 모양 | `ALARMS` 배열 반복문 밖에 `CfnAlarm` 하나를 따로 둔다 | 비교 방향·칸 수·누락 처리가 모두 달라 배열에 넣으면 공통 속성을 덮는 예외가 생긴다 |
| 시험 단계(서울) | 같은 코드로 함께 만든다. 서울은 깨우기 신호가 꺼져 있어(`ruleState: 'DISABLED'`) 늘 ALARM이고, 메일 구독이 없어(`AlertsEmailSubscription`은 운영만) 메일은 가지 않는다 | "운영에서만 만든다" 갈림길을 두지 않는다. 서울에서 ALARM이 되는 것이 "기록 없음 → 울림"을 보여 주는 확인도 된다 |
| 깨우기 간격 가드 | 가드 테스트가 깨우기 규칙이 `rate(5 minutes)`이고 알람 창(15분)보다 짧은지 확인한다 | 누가 신호 간격을 늘리면 알람이 늘 울린다. 실수를 테스트로 먼저 막는다 |

**위험 관리**

- **오경보**: 깨우기 규칙을 끄거나 간격을 늘리면 울린다(가드 테스트가 간격은 막는다). AWS 지표 전송이 10분 넘게 늦어도 울릴 수 있다. 울리면 먼저 사이트와 `/api/actuator/health`를 열어 본다고 런북에 적는다.
- **못 잡는 것**: DB 장애(앱은 503을 정상 실행으로 돌려준다)와 앱이 떠 있는데 특정 기능만 깨진 경우. 이것은 지금처럼 업타임 검사와 기존 알람이 맡는다.
- **비용**: 알람 9개가 된다. 무료 10개를 리전 합산으로 세는지는 확인하지 않았다(합산이면 9개로 무료 안, 서울 4개를 따로 세도 무료 안).

## 세부 계획

### infra PR (`link-sphere-infra`)

| 위치 | 변경 내용 |
| --- | --- |
| `lib/baseline-stack.ts` | `CfnAlarm` `NoInvocationsAlarm`: 이름 `link-sphere-api-no-invocations`, 영어 설명(CloudFormation 비ASCII 문제, 같은 파일 주석), `AWS/Lambda` `Invocations`, `FunctionName` 차원, `Sum`, 300초 × 3칸, 3칸 모두, `LessThanThreshold` 1, `breaching`, 기존과 같은 SNS 주제. 왜 `breaching`인지 한 줄 주석 |
| `test/guards.test.ts` | 두 단계에서: 새 알람이 위 속성을 갖는지, 깨우기 규칙 `ScheduleExpression`이 `rate(5 minutes)`이고 알람 창(300 × 3초)보다 짧은지 |
| `README.md` 211줄 표 | "CloudWatch 알람 4개" → 5개, 새 이름 더함 |

### BE 문서 PR (`link-sphere_BE_NEW`)

| 위치 | 변경 내용 |
| --- | --- |
| `docs/DEPLOY.md` 4-1 "알아채는 길" | 새 알람이 잡는 것, 잡는 근거(문서 인용), 확인한 것과 못 한 것. "이슈 61번에 남겼다" 문장을 결과로 바꾼다 |
| `docs/TRAFFIC-MANAGEMENT.md` §8-2 | 알람 표에 행 추가, "알람 3개" 숫자를 실제(이미지 검사 알람 포함 5개)로 고친다, 울렸을 때 먼저 볼 것 |
| `docs/plans/2026-12-23-api-stall-alarm.md`(신규) | 이 계획 사본과 구현 결과 블록 |

- CHANGELOG: 앱 동작이 바뀌지 않는 문서 변경이라 쓰지 않는다(BE 지침에 따라 다시 확인).
- 순서: infra PR 병합·배포·확인 → BE 문서 PR(확인 결과를 문서에 적어야 해서).

### 마무리

- infra 이슈 61에 결과 댓글: ①은 이 알람, ②·③은 하지 않기로 함(사용자 결정 12-23). 그리고 닫는다.
- 메모리에 진행 기록.

## 영향 범위

- 사용자 화면·API·데이터: 바뀌지 않는다.
- 운영 메일: API가 15분 동안 실행되지 않으면 경보 메일, 회복되면 메일 없음(기존 알람처럼 `okActions: []`).
- 서울 시험 단계: 새 알람이 늘 ALARM(메일 없음).
- 되돌리기: infra PR을 되돌리면 알람이 지워진다. 데이터 영향 없음.

## 검증 방법

1. **테스트 먼저**: 가드 테스트를 먼저 써서 실패를 확인하고, 구현 뒤 통과. 구현에서 `breaching`을 `notBreaching`으로 잠깐 바꿔 테스트가 잡는지 본다.
2. **PR 검사**: infra CI(`pnpm test`, synth, 린트) 통과. `cdk diff`에 새 알람 하나만 더해지는지.
3. **배포 뒤(읽기 전용 키)**
   - `aws cloudwatch describe-alarms --alarm-names link-sphere-api-no-invocations --region ap-northeast-1` → 15분 뒤 `OK`(깨우기 신호가 돌고 있으니).
   - 서울(`ap-northeast-2`)의 같은 알람 → 15분 뒤 `ALARM`(기록 없음이 울림으로 이어진다는 확인).
   - 드리프트 검사 0.
4. **메일까지 가는지(사용자, 선택)**: CloudShell에서 알람 상태를 잠깐 ALARM으로 바꿔 메일이 오는지 보는 시험이 있다. 운영 알람을 손으로 바꾸는 일이라 그때 따로 묻고, 하지 않으면 "메일 경로는 기존 알람과 같은 주제라 확인 생략"으로 기록한다.

**완료 조건**: 운영에 `link-sphere-api-no-invocations`가 있고 상태가 `OK`이며, 서울 같은 알람이 `ALARM`, 드리프트 0, 가드 테스트 통과, BE 문서 두 곳이 새 알람을 설명하고, 이슈 61이 결과와 함께 닫혔다. 기존 알람 4개와 깨우기 규칙은 바뀌지 않는다.

## 남은 것

- **운영에서 처음 확인되는 것**: 실제 멈춤 상태에서 울리는지는 일부러 멈출 수 없어 확인하지 못한다. 문서 근거와 서울의 "기록 없음 → ALARM"으로 대신한다.
- **병합 승인 2번**: infra PR, BE 문서 PR 각각.
