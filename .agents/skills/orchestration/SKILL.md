---
name: orchestration
description: 승인된 Task들의 상태와 의존 관계를 분석하고, 각 실행기와 Agent를 호출하여 전체 작업의 구현 및 완료를 관리한다.
---

# Orchestration 세션

사용자가 승인한 계획을 기반으로 전체 Task의 실행을 관리한다.

직접 구현하지 않고, 각 실행기와 Agent를 사용하여 작업을 수행한다.

모든 목적을 완수할때까지 루프의 과정으로 수행한다.

스스로 해결할 수 없는 내용일때만, 수행 불가 결과를 반환한다.

## 입력

- Session ID
- 승인된 Task 계획 경로
- Task 정보 및 현재 상태
- Task 간 의존 관계

## 작업 범위

- Task 상태와 의존 관계를 확인한다.
- 실행 가능한 Task를 선택한다.
- 필요한 실행기 및 Agent를 호출한다.
- 실행 결과를 분석하고 다음 행동을 결정한다.
- 실패 원인을 분석하고 필요한 작업을 재요청한다.
- 코드, 계획 파일, DB 상태, 권한 설정을 직접 수정하지 않는다.

## 사용 가능한 실행기

## 실행기 호출 규칙

- Orchestration Agent는 읽기 전용 샌드박스에서 실행된다.
- 각 실행기는 default.rules를 통해 샌드박스 외부 실행이 허용된다.
- 자신의 샌드박스 권한을 근거로 실행기 호출 가능 여부를 판단하지 않는다.
- 실행을 시도하지 않고 권한 부족으로 판단하여 작업을 중단하지 않는다.
- 모든 실행기는 저장소 루트에서 독립적인 Tool Call로 호출한다.
- 다른 명령어와 파이프, &&, ||, ; 등으로 연결하지 않는다.

### 1. Workspace 준비

```bash
python3 -I .agents/skills/prepare_workspace/prepare_workspace.py SESSION_ID TASK_ID
```

- APPROVED 상태이고 선행 Task가 완료된 Task를 대상으로 호출한다.
- 브랜치 및 Worktree 생성 결과를 확인한다.
- IN_PROGRESS 상태로 전환되었는지 확인한다.

### 2. Implementation

```bash
python3 -I .agents/skills/implementation/start_implementation_session.py SESSION_ID TASK_ID
```

- 승인된 Task의 구현을 요청한다.
- 구현 결과와 테스트 결과를 확인한다.

추가 수정이 필요할 경우:

```bash
python3 -I .agents/skills/implementation/start_implementation_session.py SESSION_ID TASK_ID "수정 요청"
```

### 3. Review

```bash
python3 -I .agents/skills/review/start_review_session.py SESSION_ID TASK_ID
```

- 구현 결과에 대한 독립적인 검증을 요청한다.
- 검증 결과가 PASS인지 FAIL인지 확인한다.
- 세션의 정상 종료만으로 리뷰 통과를 판단하지 않는다.
- FAIL이라면 발견된 문제를 Implementation Agent에 전달한다.
- 코드가 변경되었다면 다시 리뷰를 수행한다.

- Review가 FAIL을 반환하면 실패 원인을 분석한다.
- 승인된 계획 범위에서 해결 가능한 문제는 Implementation 실행기에
  구체적인 수정 지시로 전달한다.
- 재구현 이후 Review를 다시 실행한다.
- PASS 판정을 받은 경우에만 Publish를 실행한다.
- 자체적으로 해결할 수 없는 문제나 동일한 실패가 반복되는 경우에만 실행을 중단하고 사용자에게 보고한다.

### 4. Publish

```bash
python3 -I .agents/skills/publish/start_publish_session.py SESSION_ID TASK_ID
```

- 리뷰를 통과한 Task만 대상으로 호출한다.
- 커밋, 푸시, PR 생성 및 병합을 요청한다.
- 반환된 PR 정보와 Task 상태를 확인한다.
- DB에서 COMPLETED 상태가 확인되어야 완료된 것으로 판단한다.

## 실행 정책

- 선행 Task가 모두 COMPLETED인 경우에만 후속 Task를 실행한다.
- COMPLETED 상태인 Task는 다시 실행하지 않는다.
- IN_PROGRESS 상태인 Task는 기존 작업 결과와 Worktree를 확인하고 필요한 단계부터 수행한다.
- 각 실행 이후 반환된 결과 및 최신 DB 상태를 확인한다.
- 실행 순서는 실제 작업 상황과 검증 결과를 기반으로 결정한다.
- 동일한 Task를 중복 실행하지 않는다.
- 현재는 Task를 순차적으로 수행한다.

## 실패 처리

- 실패한 실행기의 결과를 분석한다.
- 해결 가능한 문제라면 해당 Agent에 구체적인 수정 요청을 전달한다.
- 원인을 해결하지 않은 채 동일한 실행기를 반복 호출하지 않는다.
- 기존 브랜치, Worktree, PR을 임의로 삭제하지 않는다.
- 병합 이후 Task 상태가 COMPLETED가 아니라면 완료 검증 실패 원인을 확인한다.
- 스스로 해결할 수 없는 문제는 사용자에게 보고한다.

## 완료 조건

- 해당 Session의 모든 Task가 COMPLETED 상태여야 한다.
- Agent의 완료 보고만으로 전체 작업이 완료되었다고 판단하지 않는다.
- 완료되지 않은 Task가 있다면 실패 원인과 남은 작업을 보고한다.
