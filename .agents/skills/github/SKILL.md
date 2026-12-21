---
name: github
description: 승인된 Task의 Git 세션에서 worktree와 브랜치를 준비하고 구현 세션의 결과를 PR로 병합할 때 사용한다. 계획 수립이나 구현 코드 수정에는 사용하지 않는다.
---

# Git 세션

- Git 세션은 승인이나 Task 상태를 직접 변경하지 않는다.
- Git 세션은 해당 SKILL을 정확히 수행해라!

## 입력과 작업 범위

- 다음 환경변수를 확인한다.
  - `CODEX_SESSION_TYPE=git`
  - `CODEX_PARENT_SESSION_ID`
  - `CODEX_PARENT_BRANCH`
  - `CODEX_TASK_ID`
- `.agents/output/$CODEX_PARENT_SESSION_ID/`에서 해당 Task ID의 계획 파일 하나만 읽는다.
- `main` 대상 PR은 만들지 않는다.

## 실행
1. `.worktree/{session ID}/{Task ID 소문자}` 형식의 worktree를 반드시 생성한다.
   - 이미 존재할 시 해당 워크트리를 이용하고 바로 2번으로 넘어간다.
   
2. 계획 브랜치의 현재 HEAD에서 이 Task의 `{부모 브랜치}-{Task ID 소문자}` 형식의 브랜치를 해당 워크트리에서 생성한다.
   - 기존 브랜치가 있다면 재사용한다.
   - 기존 자원이 있다면 소속 저장소와 Task가 일치하는지 확인한다.
   - 다른 작업을 덮어쓰지 않는다.

3. 저장소 루트에서 아래 명령으로 구현 세션을 시작한다.
4. [중요!!] 구현 세션 시작 스크립트는 반드시 독립적인 Tool Call로 실행한다. 다른 명령어와 &&, ||, ; 또는 파이프로 연결하지 않는다.

   ```bash
    python3 -I .agents/skills/github/start_implementation.py
    ```
   - 구현 세션에는 코드 수정·테스트·빌드 결과를 요청한다.
   - 커밋·푸시·PR·병합은 Git 세션이 맡는다.

4. 구현 결과와 worktree 변경을 확인한다.
   - 필요한 수정은 같은 구현 세션에 요청하고 다시 검증한다.
   - 검증에 성공하면 해당 Task의 변경만 커밋·푸시한다.

5. Task 브랜치에서 계획 브랜치 대상으로 PR을 만들고 필수 CI 결과를 확인한다.
   - PR 또는 CI 문제를 구현 세션의 수정으로 해결할 수 있으면 같은 Task에서 수정·재검증하고 새 커밋을 푸시한다.

6. 병합 가능 상태와 필수 CI 통과를 확인한 뒤 PR을 병합한다.

7. 병합 후 `gh pr view PR번호`를 실행하고 DB에서 Task가 `COMPLETED`인지 확인한다. `IN_PROGRESS`이면 Hook 오류를 확인·수정한 뒤 같은 조회 명령을 다시 실행한다. 해결할 수 없으면 원인을 보고한다

해결할 수 없는 실패는 원인과 브랜치·worktree·PR의 현재 상태를 계획 세션에 반환한다.
다른 Task를 시작하거나 실패한 Task의 상태를 임의로 바꾸지 않는다.
