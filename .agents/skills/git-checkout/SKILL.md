---
name: git-checkout
description: 원격의 main을 로컬 main에 동기화한 뒤 사용자에게 확인한 브랜치명으로 작업 브랜치를 안전하게 생성하거나 전환한다.
---

# Git Checkout

## Boundary

### Always
- 브랜치명은 사용자에게 {버전}/{행위}/{세부}로 확인받는다.
  - ex) `v1/feat/product-create-usecase`
### Ask First
- 스크립트 수행에 충돌이 나거나 불가능할 시 즉시 사용자에게 질의한다.
### Never
- 스크립트 수행에 문제가 생길 시 임의로 다른 명령어를 수행하지 않는다.

## Input Contract
- 사용자의 자연어 명령

## Responsibilities
- 사용자에게 {버전}/{행위}/{세부}로 브랜치명을 질의한다.
- [checkout.sh](scripts/checkout.sh)를 `bash scripts/checkout.sh {버전}/{행위}/{세부}`로 수행한다.

## Output Contract
- 작업 브랜치명
- 기준 커밋 ID
- 스크립트 실행 결과

## Verification Gate
- [ ] 스크립트가 정상 수행되었는가?
- [ ] 스크립트가 정상 종료되었는가?
- [ ] 현재 브랜치가 확인받은 브랜치와 일치하는가?

## Failure Policy
- 실패 원인을 사용자에게 전달하고 중단한다.

## Exit Criteria
- Verification Gate를 모두 만족하면 완료한다.
