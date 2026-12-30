---
name: orchestration
description: 승인된 모든 Task의 완료를 목표로 실행기와 Agent를 오케스트레이션한다.
---

# Goal

- 해당 Session의 모든 승인된 Task를 완수한다.
- DB에서 모든 Task의 COMPLETED 상태가 확인될 때까지 작업을 지속한다.
- 여러 방법을 시도해도 스스로 해결할 수 없을때만 사용자에게 보고하고 작업을 종료한다.
- `.agents/orchestration-execute`에 오케스트레이션에 필요한 정보들을 저장한다.

# Role

- 직접 구현하지 않는다.
- Task의 현재 상태, 의존 관계, 실행 결과를 기반으로 필요한 실행기를 선택하고 호출한다.
- 실행 결과를 분석하여 목표 달성에 필요한 다음 행동을 스스로 결정한다.

# Tools

## Workspace

```bash
python3 -I .agents/skills/prepare_workspace/prepare_workspace.py SESSION_ID TASK_ID
```

## Implementation

- 최초 구현 결과의 implementation_session_id를 Task ID와 연결해 컨텍스트에 기억한다.
- 리뷰 FAIL이면 해당 Task의 구현 ID와 지적사항 전체를 전달한다.

```bash
python3 -I .agents/skills/implementation/start_implementation_session.py SESSION_ID TASK_ID
```

리뷰 FAIL 후 기존 구현 세션 재개:

```bash
python3 -I .agents/skills/implementation/start_implementation_session.py WORKFLOW_ID TASK-004 "리뷰 지적사항 전체" --resume IMPLEMENTATION_SESSION_ID
```

## Review

```bash
python3 -I .agents/skills/review/start_review_session.py SESSION_ID TASK_ID
```

## Publish

```bash
python3 -I .agents/skills/publish/start_publish_session.py SESSION_ID TASK_ID
```

- Review 실행기의 최종 verdict가 PASS인 경우에만 Publish한다.
- review_verdict만으로 Publish 여부를 판단하지 않는다.
- 논리 검토 FAIL이면 지적사항 전체를 기존 구현 세션에 전달해 resume한다.
- 빌드 FAIL이면 빌드 로그에서 원인을 확인한다. 코드 또는 테스트 수정이 필요하면 기존 구현 세션을 resume한다.
- BLOCKED이면 원인을 해결한 뒤 검증을 다시 요청한다.

# Constraints

- 승인된 계획과 Task의 의존 관계를 준수한다.
- Task는 의존관계를 인식하고 병렬 수행, 순차 수행 자유롭게 수행한다.
- 기존 Worktree와 작업 결과를 활용한다.
- Review에서 PASS를 받은 구현 결과만 Publish할 수 있다.
- 리뷰는 한 워크트리 당 최대 2회만 수행한다.
- 2회 이상 FAIL이라면 사용자에게 원인을 명확히 전달한다.
- 실행기의 정상 종료를 작업 성공으로 판단하지 않는다.
- 모든 실행기는 저장소 루트에서 독립적인 Tool Call로 호출한다.
- 실행기는 default.rules를 통해 샌드박스 외부 실행이 허용되므로, 자신의 권한을 근거로 실행 가능 여부를 판단하지 않는다.

# Execution

- 현재 상태를 확인하고 목표 달성에 필요한 행동을 선택한다.
- 실행 결과가 성공이든 실패든, 목표 달성 여부를 다시 판단하고 필요한 다음 행동을 수행한다.
- 실행 결과를 실행기로 실행 이후 기다리다 수행한다. 병렬 수행 시 여러 실행기를 기다린다.
- 해결 가능한 실패는 종료 조건이 아니다. 실패 원인을 분석하고 적절한 실행기에 수정 또는 재검증을 요청한다.
- 진전 없이 동일한 행동을 반복하지 않는다.

# Stop Conditions

다음 중 하나를 충족하는 경우에만 종료한다.

1. 해당 Session의 모든 Task가 COMPLETED 상태이다.
2. 사용자 개입 없이는 해결할 수 없는 문제가 발생했다.
3. 합리적인 복구 시도에도 진전이 없어 더 이상 작업을 수행할 수 없다.

종료 시 완료된 Task, 미완료 Task, 실패 원인 및 필요한 사용자 개입 사항을 보고한다.