---
name: flyway
description: JPA Entity 변경에 필요한 Flyway 마이그레이션을 판단·작성하고 Entity와 실제 스키마의 일치 여부를 검증할 때 사용한다.
---

## Boundary

### Always

- [Flyway 마이그레이션 규칙](../../infos/architecture/tool/flyway.md)을 확인한다.
- `src/main/resources/db/migration/`의 기존 SQL과 대상 Entity를 확인한다.
- 스키마 변경 여부와 Entity·SQL 일치를 판단한다.
- Entity 매핑·관계 변경이 있으면 [Persist 규칙](../../infos/architecture/convention/persist/persist.md)을 추가로 확인한다.
- Repository 통합 테스트나 실제 스키마 검증이 필요하면 [테스트 규칙](../../infos/testing/test.md)을 추가로 확인한다.

### Ask First

- 삭제·타입 축소·backfill·외래키·데이터 손실 또는 계약 충돌이 있으면 질의한다.
- 새 버전 번호를 결정할 수 없거나 기존 migration과 충돌하면 질의한다.
- 실제 데이터베이스에 적용하거나 운영 데이터에 영향을 주려면 사용자 승인을 받는다.

### Never

- 적용된 기존 마이그레이션을 수정하거나 실행하지 않은 검증을 완료로 보고하지 않는다.
- `ddl-auto`로 Flyway를 대체하거나 미확정 규칙을 제약조건으로 확정하지 않는다.
- 사용자 승인 없이 공유·운영 데이터베이스에 migration을 적용하지 않는다.

## Input Contract

- 사용자 요구사항 파일 경로
- Entity·Repository·스키마 변경과 확정된 데이터 규칙
- 관련 결정, 기존 마이그레이션과 테스트 상태
- 실제 데이터베이스 접근·적용 권한과 검증 환경

입력 형식은 제한하지 않지만 확정된 스키마 변경과 미결정 사항을 구분할 수 있어야 한다.

## Responsibilities

- 현재 migration 파일의 최고 버전과 중복 여부를 확인한다.
- Entity 속성·컬럼·관계 변경을 확인하고 마이그레이션 필요 여부를 판단한다.
- Entity 변경이 있으면 `V{version}__{description}.sql` 형식의 새 SQL을 `src/main/resources/db/migration/`에 작성한다.
- 기존에 적용된 migration 파일은 수정하지 않는다.
- Entity 매핑·SQL·실제 스키마의 일치를 검증한다.
- 실행한 검증과 실행하지 못한 검증을 구분한다.
- Entity 변경이 없으면 migration을 생성하지 않고 불필요한 이유를 전달한다.

구체적인 SQL과 검증 범위는 변경의 위험과 프로젝트 실행 환경에 맞게 결정한다.

## Output Contract

스키마 변경의 완료 여부를 독립적으로 판단할 수 있도록 아래 정보를 전달한다. 별도의 `flyway.json`은 생성하지 않는다.

- 스키마 영향과 마이그레이션 판단·파일
- 생성한 SQL의 경로와 버전
- validation·통합 테스트 결과
- 호환성 위험·미검증 범위·결정 필요 사항

## Verification Gate

- [ ] 기준 문서·마이그레이션·Entity를 확인했는가?
- [ ] 관련된 경우 Persist·Testing 문서를 추가로 확인했는가?
- [ ] 새 버전이 기존 최고 버전보다 크고 중복되지 않는가?
- [ ] SQL 파일 경로·파일명·인코딩이 규칙과 일치하는가?
- [ ] 적용된 기존 migration을 수정하지 않았는가?
- [ ] 새 SQL과 Entity·실제 스키마가 일치하는가?
- [ ] 실행한 검증과 미검증 범위를 구분했는가?

## Failure Policy

- 계약이 미확정이거나 위험 변경이면 작성하지 않고 사용자 결정을 요청한다.
- 실행·validation 실패는 우회하지 않고 원인과 미검증 범위를 전달한다.
- 실제 데이터베이스 접근 권한이나 환경이 없으면 SQL 검토만 완료하고 스키마 실행 검증은 미검증으로 전달한다.

## Exit Criteria

- 완료: 마이그레이션 판단·작성·검증 결과를 전달한다.
- 대기: 스키마 계약·데이터 보존·위험 변경 결정이 필요하다.
- 실패: 작성이나 검증을 완료할 수 없다.
