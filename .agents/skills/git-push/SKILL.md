---
name: git-push
description: 기준 브랜치부터 현재 HEAD까지의 변경과 검증 상태를 확인한 뒤 승인된 원격 브랜치에 안전하게 push한다.
---

# Git Push

## Boundary

### Always

- 브랜치·원격·merge-base·전체 diff와 작업 트리를 확인한다.
- 승인된 대상에 push하고 원격 상태를 다시 확인한다.

### Ask First

- 승인·보호 브랜치·이력 변경·대상이 불명확하면 질의한다.

### Never

- 전체 변경·검증·승인 확인 없이 push하지 않는다.
- 비밀·산출물·범위 밖 변경이나 승인 없는 강제 push를 수행하지 않는다.

## Input Contract

- 현재·대상 브랜치, 기준 브랜치와 merge-base
- 승인 상태와 테스트·빌드·리뷰 결과

## Responsibilities

- 전체 커밋·diff·검증·범위·비밀 정보를 확인한다.
- 승인된 대상에 push하고 로컬·원격 HEAD를 대조한다.

## Output Contract

- 기준·대상 브랜치와 전체 변경 요약
- 작업 트리·검증·원격 반영 결과
- 미해결 사항

## Push Summary

- 기준 브랜치부터 현재 HEAD까지의 변경, 커밋, 검증, 원격 반영과 미해결 사항을 요약한다.
- 확인하지 못한 항목은 성공으로 표시하지 않는다.

## Verification Gate

- [ ] 대상·merge-base·전체 diff를 확인했는가?
- [ ] 작업 트리·검증·승인을 확인했는가?
- [ ] push 후 로컬·원격 HEAD가 일치하는가?

## Failure Policy

- 대상·검증·승인이 없거나 push 후 상태를 확인하지 못하면 push하지 않고 원인을 전달한다.

## Exit Criteria

- 완료: 승인된 대상에 push하고 원격 반영을 검증한다.
- 대기: 승인·검증·사용자 결정이 필요하다.
- 실패: push 또는 필수 검증을 완료할 수 없다.
