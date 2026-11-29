---
name: tdd-implementation
description: 확정된 요구사항과 도메인 규칙을 코드로 변경할 때 실패 테스트, 최소 구현, 리팩터링 순서의 TDD 방식으로 구현한다.
---

## Boundary

### Always

- 필수 Architecture·Domain·Testing 문서를 읽고 관련 규칙을 적용한다.
- 실패 테스트 → 최소 구현 → 리팩터링 순서를 지킨다.
- 기존 변경과 요청 범위 밖 코드를 보존한다.
- 모든 규칙 시나리오가 하나 이상의 테스트로 검증되도록 한다.

### Ask First

- 규칙·공개 계약이 미확정이거나 파괴적·범위 밖 변경이 필요하면 질의한다.
- 규칙 시나리오를 적절한 테스트 계층에 배치할 수 없으면 질의한다.

### Never

- 실패 테스트 없이 구현하거나 규칙을 약화·우회하지 않는다.
- 검증되지 않은 구현을 완료로 전달하지 않는다.

## Input Contract

- 사용자 요구사항 파일 경로
- `domain-requirement-analyze.json` 경로
- `code-requirement-analyze.json` 경로
- 확정 요구사항·도메인 규칙·코드 변경 범위
- 필수 문서와 기술 제약

입력 형식은 제한하지 않지만 확정 사항과 미해결 사항을 구분할 수 있어야 한다.

## Responsibilities

- 입력받은 `domain-requirement-analyze.json`을 읽고 도메인 적용 규칙·불변식·생명주기를 파악한다.
- 입력받은 `code-requirement-analyze.json`을 읽고 도메인 모듈 관리 방식, 구현 계층 규칙, 예시 코드를 파악한다.
- [test.md](../../infos/testing/test.md)를 읽고 테스트 규칙을 파악한다. 도메인 문서는 `.agents/infos/domain/`, 아키텍처 문서는 `.agents/infos/architecture/`에서 확인한다.
- 요구사항·불변식을 테스트와 구현에 연결한다.
- 테스트 구현 Steps
  - 1. 입력받은 `domain-requirement-analyze.json`의 각 규칙 시나리오마다 최소 하나의 실패 테스트를 작성한다.
    - 1-1. 테스트 계층과 테스트 수는 `code-requirement-analyze.json`의 `testScope`를 따른다.
    - 1-2. 이때, `@DisplayName("[INV-001] 요구사항 설명")`과 같이 JSON의 ID와 설명을 그대로 사용한다.
    - 1-3. 하나의 규칙에 여러 경계 조건이 필요하면 여러 테스트를 작성한다.
  - 2. 해당 테스트를 만족시키는 최소 구현을 도메인 모듈 관리 방식, 구현 계층 규칙, 예시 코드에 맞춰 작성한다.
  - 3. Git Bash에서 `./gradlew test --tests "{테스트클래스명}"`, PowerShell에서 `./gradlew.bat test --tests "{테스트클래스명}"`을 수행해 통과를 확인한다.
  - 4. 테스트 통과 후 다음 규칙 시나리오로 진행한다.
  - 5. 최종 시 입력받은 `domain-requirement-analyze.json`의 모든 규칙 시나리오가 최소 하나 이상의 테스트로 검증되어야 한다.
- 최종 구현 완료 시 아래 스크립트를 저장소 루트에서 수행한다.
  - `python .agents/skills/tdd-implementation/scripts/verify-test-spec.py {domain-requirement-analyze.json 경로} {작성한 테스트클래스 경로}`

## Output Contract

- 구현 코드 및 테스트 코드를 저장한다.
- 구현 결과를 사용자 요구사항 파일과 같은 디렉터리의 `tdd-implementation.json`에 저장한다.
- 구현 결과에는 다음 정보를 포함한다.
    - 불변식 ID별 테스트 결과
    - JUnit 테스트 실행 결과
    - verify-test-spec.py 실행 결과
    - `git diff --name-only`와 untracked 파일 확인 결과
    - 미검증 항목과 남은 위험

## Verification Gate

- [ ] 구현 전 테스트가 실패했는가?
- [ ] 최소 구현 후 테스트가 통과했는가?
- [ ] 요구사항·불변식·문서 규칙을 대조했는가?
- [ ] 모든 JSON 규칙 시나리오가 최소 하나 이상의 테스트로 검증되는가?
- [ ] 모든 JSON 규칙 시나리오가 정확한 `@DisplayName("[ID] 설명")`으로 테스트에 대응하는가?
- [ ] 테스트 계층과 범위가 `testScope`와 일치하는가?
- [ ] Git Bash 또는 PowerShell의 Gradle Wrapper 테스트가 통과했는가?
- [ ] `verify-test-spec.py`가 정상 종료했는가?
- [ ] Git diff와 untracked 확인 결과가 요청 범위와 일치하는가?
- [ ] 범위 밖 변경이 없는가?

## Failure Policy

- 미확정 규칙·필수 문서·검증 환경 문제가 있으면 중단하고 원인을 전달한다.

## Exit Criteria

- 완료: 문서·구현·검증을 완료한다.
- 대기: 사용자 결정·권한·환경이 필요하다.
- 실패: 구현 또는 필수 검증을 완료할 수 없다.
