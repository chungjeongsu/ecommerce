---
name: implementation
description: Git 세션이 준비한 Task worktree에서 승인된 계획을 코드로 구현하고 테스트할 때 사용한다. 브랜치·PR·병합 작업에는 사용하지 않는다.
---

# 구현 세션

Git 세션이 지정한 **하나의 Task**를 구현한다.
Git 세션이 브랜치와 worktree를 준비하며, 구현 세션은 그 worktree에서 시작한다.

## 입력과 작업 범위

- `CODEX_SESSION_TYPE=implementation`, `CODEX_PARENT_SESSION_ID`, `CODEX_TASK_ID`, `CODEX_TASK_BRANCH`를 확인한다.
- Git 세션이 전달한 해당 Task의 계획 파일과 관련 `.agents/infos` 문서를 읽는다.
  계획 파일은 부모 저장소의 `.agents/output/$CODEX_PARENT_SESSION_ID/`에 있다.
- 코드와 테스트는 자신의 Task worktree에서만 수정한다.
  계획 파일, DB 상태, 다른 Task의 worktree는 수정하지 않는다.
- Task 선택, 브랜치·worktree 준비, 커밋·푸시, PR 생성·병합은 Git 세션의 책임이다.

## 구현과 결과 전달

1. 승인된 Task 계획의 요구사항과 완료 조건을 확인한다.
   필요한 도메인·구현·테스트 규칙은 `.agents/infos`의 진입점과 관련 하위 문서에서 읽는다.

2. 자신의 worktree에서 해당 Task의 코드와 테스트를 작성한다.
   테스트·빌드 결과를 확인하고 실패하면 원인을 찾아 수정한다.

3. 변경 파일과 검증 결과를 Git 세션에 반환한다.
   완료하지 못했다면 실패 원인과 남은 작업을 구체적으로 전달한다.
   Git 세션이 추가 수정을 요청하면 같은 Task의 worktree에서 수정·재검증한다.
