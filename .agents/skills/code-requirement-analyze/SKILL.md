---
name: code-requirement-analyze
description: 확정된 요구사항을 현재 코드와 아키텍처·테스트 규칙에 대조해 변경 대상, 기술 제약, 테스트 범위와 인프라 영향으로 변환한다. 코드와 문서는 수정하지 않는다.
---

# Code Requirement Analyze

## Boundary

### Always

- 확정 요구사항과 미해결 사항을 구분하고 관련 문서·코드 경로를 확인한다.
- 사실과 기술적 추론을 구분한다.
- `architecture-directory.md`와 `spring-modulith.md`를 항상 읽는다.
- 변경 범위에 따라 필요한 아키텍처 컨벤션 문서를 선택해 읽는다.
- 각 불변식 ID를 구현 계층, 계층별 코드 예시, 테스트 범위와 영향으로 매핑한다.
- `schemaImpact: false`, `infraImpact: false`, 빈 `publicContract`는 해당 영향을 확인한 뒤에만 사용한다.

### Ask First

- 도메인 규칙·모듈·공개 계약이 불명확하거나 파괴적·범위 밖 변경이 필요하면 질의한다.
- 변경 범위에 필요한 아키텍처 문서나 비교할 코드 예시를 선택할 수 없으면 질의한다.
- 불변식 ID를 구현 계층·테스트 범위와 연결할 수 없으면 질의한다.
- 공개 계약·스키마·Infra 영향 여부를 확인할 수 없으면 질의한다.
- 예외 처리 변경이 필요하면 현재 범위에서는 `exception.md`를 임의로 적용하지 않고 질의한다.

### Never

- 도메인 규칙을 결정하거나 코드·문서·마이그레이션을 수정하지 않는다.
- 확인하지 않은 영향을 `false` 또는 빈 목록으로 기록하지 않는다.

## Input Contract
- 사용자 요구사항 파일 경로
- 이전 Node가 생성한 `domain-requirement-analyze.json` 경로
- 기술 제약과 보존할 공개 동작
- 변경 대상 코드 범위

확정 사항과 미해결 사항을 구분할 수 있어야 한다.

## Responsibilities
- [spring-modulith.md](../../infos/architecture/module/spring-modulith.md)를 읽고 도메인 모듈 관리 방식과 공개 경계를 식별한다.
- [architecture-directory.md](../../infos/architecture/module/architecture-directory.md)를 읽고 구현 계층과 디렉터리 규칙을 식별한다.
- 변경 범위에 따라 `domain.md`, `application.md`, `api.md`, `presentation.md`, `persist.md`, `infra.md`, `config.md`를 선택해 읽는다.
- 예외 처리는 현재 범위에서 보류하며, 관련 변경이 필요하면 Ask First로 중단한다.
- 위 문서의 규칙과 코드 탐색을 근거로 계층별 코드 예시를 선택한다.
- 각 불변식 ID에 다음 정보를 매핑한다.
  - 구현 계층 목록
  - 계층별 코드 예시 경로와 선택 근거
  - 테스트 범위와 테스트 예시 경로
  - 공개 계약 영향
  - 스키마 영향
  - Infra 영향
- 사용자 요구사항 파일의 부모 디렉터리에 `code-requirement-analyze.json`을 생성한다.

## Output Contract
- 도메인 모듈 관리 방식과 계층 규칙을 사용자 요구사항 파일과 같은 디렉터리의 `code-requirement-analyze.json`에 출력 후 저장한다.
- JSON은 다음 구조를 따른다.

```json
{
  "architecture": {
    "documents": ["architecture-directory.md", "spring-modulith.md"],
    "moduleManagement": [],
    "layerRules": []
  },
  "invariants": {
    "INV-001": {
      "implementationLayers": ["internal/domain"],
      "codeExamples": {
        "internal/domain": [
          {
            "path": "src/main/java/example/Inventory.java",
            "reason": "같은 Aggregate 불변식 검증 방식을 사용한다."
          }
        ]
      },
      "testScope": ["domain unit test"],
      "testExamples": ["src/test/java/example/InventoryTest.java"],
      "publicContract": [],
      "schemaImpact": false,
      "infraImpact": false
    }
  }
}
```
- `publicContract`가 비어 있거나 영향 Boolean이 `false`이면 해당 영향을 확인한 근거가 있어야 한다.

## Verification Gate
- [ ] 관련 문서와 코드 예시를 모두 확인했는가?
- [ ] 변경 범위에 필요한 아키텍처 문서를 선택하고 읽었는가?
- [ ] 모든 불변식에 대응하는 구현 계층을 식별했는가?
- [ ] 각 계층의 코드 예시 경로와 선택 근거를 기록했는가?
- [ ] 각 불변식의 테스트 범위와 예시를 식별했는가?
- [ ] 모듈 간 의존 관계와 공개 계약을 확인했는가?
- [ ] 변경·테스트·스키마·Infra 영향을 확인했는가?
- [ ] 확인하지 않은 영향을 `false` 또는 빈 목록으로 기록하지 않았는가?
- [ ] 모든 기술적 판단에 근거가 있는가?
- [ ] 도메인 규칙을 임의로 결정하지 않았는가?
- [ ] 기존 코드·문서를 수정하지 않았는가?
- [ ] 산출물이 Output Contract를 준수하는가?

하나라도 확인, 검증 통과하지 못하면 분석 완료로 처리하지 않는다.

## Failure Policy

- 필수 문서·코드·근거가 없으면 누락 범위를 전달하고 중단한다.
- 아키텍처 문서 간 충돌이나 코드 예시의 책임 불일치가 있으면 사용자에게 질의하고 중단한다.

## Exit Criteria

- 완료: 요구사항을 검증 가능한 코드 변경 범위로 변환한다.
- 대기: 도메인 결정·기술 선택·추가 정보가 필요하다.
- 실패: 필수 분석을 완료할 수 없다.
