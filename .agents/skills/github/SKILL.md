---
name: github
description: 승인된 Task의 Git 세션에서 worktree와 브랜치를 준비하고 구현 세션의 결과를 PR로 병합할 때 사용한다. 계획 수립이나 구현 코드 수정에는 사용하지 않는다.
---

# Git 세션

이 스킬은 `start_git_session.py`가 시작한 **하나의 Task**에만 적용한다.

시작 명령은 승인된 계획과 선행 Task 완료를 확인하고 Task를 `진행 중`으로 기록한다.
Git 세션은 승인이나 Task 상태를 직접 변경하지 않는다.

## 입력과 작업 범위

- 다음 환경변수를 확인한다.
  - `CODEX_SESSION_TYPE=git`
  - `CODEX_PARENT_SESSION_ID`
  - `CODEX_PARENT_BRANCH`
  - `CODEX_TASK_ID`
- `.agents/output/$CODEX_PARENT_SESSION_ID/`에서 해당 Task ID의 계획 파일 하나만 읽는다.
- Git 작업은 해당 Task의 브랜치와 `.worktree/$CODEX_TASK_ID`에서 수행한다.
  계획 파일, 다른 Task의 worktree, DB를 수정하지 않는다.
- `main` 대상 PR은 만들지 않는다.
  모든 Task PR이 계획 브랜치에 병합된 뒤 `main` PR은 사람이 진행한다.

## 실행

1. 계획 브랜치의 현재 HEAD에서 이 Task의 고유 브랜치와 worktree를 준비한다.
   기존 자원이 있다면 소속 저장소와 Task가 일치하는지 확인한다.
   다른 작업을 덮어쓰지 않는다.

2. 저장소 루트에서 아래 명령으로 구현 세션을 시작한다.
   시작 명령이 Task worktree·브랜치를 확인하고 `gpt-6-luna` 구현 세션을 실행한다.

   ```bash
   python3 -I .agents/skills/github/start_implementation.py "$CODEX_TASK_ID"
   ```

   구현 세션에는 코드 수정·테스트·빌드 결과를 요청한다.
   커밋·푸시·PR·병합은 Git 세션이 맡는다.

3. 구현 결과와 worktree 변경을 확인한다.
   필요한 수정은 같은 구현 세션에 요청하고 다시 검증한다.
   검증에 성공하면 해당 Task의 변경만 커밋·푸시한다.

4. Task 브랜치에서 계획 브랜치 대상으로 PR을 만들고 필수 CI 결과를 확인한다.
   PR 또는 CI 문제를 구현 세션의 수정으로 해결할 수 있으면 같은 Task에서 수정·재검증하고 새 커밋을 푸시한다.

5. 병합 가능 상태와 필수 CI 통과를 확인한 뒤 PR을 병합한다.
   병합 명령 이후 `PostToolUse`가 실제 GitHub 병합 결과를 검증해 Task를 `완료`로 기록한다.
   반환 전에 Task 상태가 `완료`인지 확인한다.
   Git 세션의 보고만으로 완료를 주장하지 않는다.

해결할 수 없는 실패는 원인과 브랜치·worktree·PR의 현재 상태를 계획 세션에 반환한다.
다른 Task를 시작하거나 실패한 Task의 상태를 임의로 바꾸지 않는다.
