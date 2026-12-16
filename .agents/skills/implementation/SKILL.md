---
name: implementation
description: 전체 승인된 계획의 Task를 WSL에서 별도 Codex 프로세스와 Git worktree로 실행한다. Task 병렬 구현을 시작하거나 이어갈 때 사용한다.
---

# Implementation

## Task 실행

계획은 `/mnt/c/ecommerce/.agents/output/{session_id}/{task_id}-{task_name}.md`에서 읽는다. 디렉터리의 `session_id`가 부모 Session ID다.

1. 계획의 `task_id`와 `depends_on`을 읽고, 선행 Task가 DB에서 모두 `COMPLETED`인 Task를 선택한다. 변경 대상이 충돌하지 않는 독립 Task는 병렬 실행할 수 있다.
2. Task마다 독립된 worktree와 브랜치를 준비한다. 새 브랜치는 최신 원격 기본 브랜치에서 만든다. 같은 Task를 재실행할 때는 브랜치명과 Task 번호에 따른 worktree 경로를 유지한다. 기존 worktree는 저장소와 브랜치가 일치할 때 재사용한다.
3. Task마다 아래 bash 명령인 **새 Codex 프로세스**를 실행한다. 각 변수를 실제 값으로 설정한다.

```bash
CODEX_PARENT_SESSION_ID="$parent_session_id" CODEX_TASK_ID="$task_id" CODEX_TASK_BRANCH="$task_branch" \
  codex exec --profile task -C "$worktree" \
  "계획 파일 $plan_path를 읽고 $task_id만 구현하세요. 계획과 AGENTS.md의 규칙을 따르고 변경 사항을 검증하세요. 완료한 작업을 커밋·푸시하고 PR을 생성하세요. 필수 CI가 통과하면 PR을 병합하세요."
```

- 계획 파일은 메인 저장소에서 읽고 수정하지 않는다. 
- 자식은 자신의 worktree에서만 구현하며 DB 상태를 직접 수정하지 않는다.
- PR의 병합 대상은 저장소의 기본 브랜치다.
- `git fetch`, `git worktree add`, `codex exec --profile task`가 부모의 `planning` 샌드박스에서 거부되면 해당 명령만 일회성 실행 승인을 요청한다. 

## 완료 확인과 다음 Task

자식 프로세스가 끝나면 GitHub의 PR 상태를 DB에 재반영한다.

```bash
PYTHONPATH=/mnt/c/ecommerce/.codex/hooks \
  python3 /mnt/c/ecommerce/.agents/skills/implementation/reconcile_task.py \
  "$parent_session_id" "$task_id" "$worktree"
```

- GitHub 조회가 부모의 네트워크 권한에 막히면 복구 명령만 일회성 실행 승인을 요청한다.
- 종료 코드와 DB의 Task 상태를 모두 확인한다. 종료 코드만으로 완료 처리하지 않는다.
- PR이 없거나 병합되지 않았다면 실패 이유와 worktree·PR 상태를 확인하고 같은 Task ID로 이어서 수행한다.
- `COMPLETED`가 된 Task에 의존하는 다음 Task를 시작한다. 모든 Task가 완료되면 부모 Session의 `COMPLETED` 상태를 확인하고 결과를 보고한다.



