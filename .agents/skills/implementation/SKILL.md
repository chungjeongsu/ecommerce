# Implementation

## Task 실행

계획은 부모 저장소의 .agents/output/{session_id}/{task_id}-{task_name}.md에서 읽는다. 디렉터리의 session_id가 부모 Session ID다.

- 해당 TASK의 승인된 계획과 관련 .agents/infos 문서를 확인하세요.
- 자신의 worktree에서만 변경하고 계획 파일과 DB 상태는 수정하지 마세요.
- 변경 사항과 테스트 결과를 확인하세요. 실패하면 원인과 브랜치·PR 상태를 구체적으로 보고하세요.
-

1. 계획의 task_id와 depends_on을 읽고, 선행 Task가 DB에서 모두 COMPLETED인 Task를 선택한다. 변경 대상이 충돌하지 않는 독립 Task는 병렬 실행할 수 있다.
2. 구현 시작 시 현재 부모 브랜치명을 parent_branch로 기록한다.
3. Task마다 독립된 worktree와 브랜치를 준비한다.
4. worktree 경로는 저장소의 .worktree/$task_id(예: .worktree/TASK-001)다.
5. 새 Task 브랜치는 부모 브랜치의 HEAD에서 만든다.
6. 기존 worktree는 저장소와 Task 브랜치가 일치할 때만 재사용한다.
7. 브랜치만 남아 있다면 부모 브랜치의 기준 커밋을 포함하는지 확인하고, 예전 기준에서 만들어진 브랜치라면 새 Task 브랜치를 만든다.
8. 재시도할 때는 같은 Task 브랜치와 worktree를 유지한다.
9. 자식에게는 해당 Task의 계획 파일만 전달한다.
10. plan_path는 Task worktree에서 부모 저장소의 계획 파일을 가리키는 상대 경로(예: ../../.agents/output/$parent_session_id/TASK-001-add-option-api.md)로 설정한다.
11. 부모 작업 트리의 미커밋 코드와 다른 Task 계획은 복사하지 않는다.
12. 자식이 커밋할 때 이 훅 파일은 변경 대상에서 제외한다.
13. Task마다 아래 bash 명령인 새 Codex 프로세스를 실행한다. 각 변수를 실제 값으로 설정한다.

```bash
CODEX_PARENT_SESSION_ID="$parent_session_id" \
CODEX_PARENT_BRANCH="$parent_branch" \
CODEX_TASK_ID="$task_id" \
CODEX_TASK_BRANCH="$task_branch" \
CODEX_HOME="$task_codex_home" \
codex exec --profile task -C "$worktree" \
--model gpt-6-luna \
-c 'model_reasoning_effort="medium"' \
"계획 파일 $plan_path를 읽고 $task_id만 구현하세요. 계획과 AGENTS.md의 규칙을 따르고 변경 사항을 검증하세요. 완료한 작업을 커밋·푸시하고 $parent_branch 대상 PR을 생성하세요. 필수 CI가 통과하면 PR을 병합하세요."
```

- 계획 파일은 메인 저장소에서 읽고 수정하지 않는다.
- 자식은 자신의 worktree에서만 구현하며 DB 상태를 직접 수정하지 않는다.
- PR의 병합 대상은 구현 시작 시 기록한 부모 브랜치다.
- git fetch, git worktree add, codex exec --profile task가 부모의 planning 샌드박스에서 거부되면 해당 명령만 일회성 실행 승인을 요청한다.

## 완료 확인과 다음 Task

자식 프로세스가 끝나면 GitHub의 PR 상태를 DB에 재반영한다.

```bash
PYTHONPATH=/mnt/c/ecommerce/.codex/hooks \
python3 /mnt/c/ecommerce/.agents/skills/implementation/reconcile_task.py \
"$parent_session_id" "$task_id" "$worktree" "$parent_branch"
```

- GitHub 조회가 부모의 네트워크 권한에 막히면 복구 명령만 일회성 실행 승인을 요청한다.
- 종료 코드와 DB의 Task 상태를 모두 확인한다. 종료 코드만으로 완료 처리하지 않는다.
- PR이 없거나 병합되지 않았다면 실패 이유와 worktree·PR 상태를 확인하고 같은 Task ID로 이어서 수행한다.
- COMPLETED가 된 Task에 의존하는 다음 Task를 시작한다. 모든 Task가 완료되면 부모 Session의 COMPLETED 상태를 확인하고 결과를 보고한다.