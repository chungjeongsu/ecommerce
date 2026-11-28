---
name: git-commit
description: 변경사항을 원자적인 단위로 분리하고 검증된 범위만 한글 커밋 메시지로 기록한다.
---

# Git Commit

## Boundary

### Always

- 저장소·브랜치·작업 트리·전체 diff를 확인한다.
- staged diff와 커밋 후 상태를 다시 확인한다.

### Ask First

- 범위가 불명확하거나 검증되지 않은 변경을 커밋해야 하면 질의한다.

### Never

- 전체 변경 확인 없이 커밋하거나 범위 밖·비밀·불필요 파일을 포함하지 않는다.
- 승인 없이 amend, rebase, reset 또는 강제 변경을 수행하지 않는다.

## Input Contract

- 사용자 요청·변경 범위·검증 결과
- 커밋 메시지 규칙과 미해결 사항

## Responsibilities

- 변경을 목적별로 분류하고 필요한 파일만 stage한다.
- staged diff·메시지·비밀 정보·남은 변경을 검증한다.

- 커밋 메시지는 `{type}: {한글 변경 설명}` 형식을 사용한다.

## Output Contract

- 커밋 ID·메시지·파일
- 전후 작업 트리와 검증 결과
- 남은 변경·미해결 사항

## Verification Gate

- [ ] 전체 diff·범위·검증 결과를 확인했는가?
- [ ] staged diff와 메시지가 일치하는가?
- [ ] 커밋 후 상태를 확인했는가?

## Failure Policy

- 범위·검증·결과 확인에 실패하면 커밋하지 않고 원인과 상태를 전달한다.

## Exit Criteria

- 완료: 검증된 범위만 커밋한다.
- 대기: 사용자 결정이나 추가 검증이 필요하다.
- 실패: 커밋 또는 필수 검증을 완료할 수 없다.
