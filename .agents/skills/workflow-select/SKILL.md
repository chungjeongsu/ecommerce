---
name: workflow-select
description: 사용자의 자연어 요청을 사용 가능한 Workflow와 비교해 적합한 Workflow 및 첫 실행 노드를 선택할 때 사용한다.
---

## Boundary

### Always

- 사용자의 목적과 후보 Workflow의 frontmatter를 비교한다.
- 선택된 Workflow의 첫 노드와 조건부 분기를 확인한다.

### Ask First

- 둘 이상의 Workflow가 적용되거나 목적·범위가 불명확하면 후보를 제시하고 질의한다.

### Never

- 근거 없이 선택하거나 적합한 Workflow가 없는데 대체하지 않는다.
- 선택 단계에서 후속 분석·구현을 수행하지 않는다.

## Input Contract

- 사용자의 자연어 요청
- 후보 Workflow frontmatter

## Responsibilities

- 목적과 기대 결과를 파악하고 후보를 비교한다.
- Workflow, 첫 실행 노드, 유지할 결정과 확인 필요 여부를 전달한다.

## Output Contract

다음 노드가 실행 여부와 입력 범위를 판단할 수 있도록 아래 정보를 전달한다.

- 요청 원문
- 선택 Workflow와 근거
- 다음 노드·유지할 결정·현재 상태
- 사용자 확인 필요 여부

## Verification Gate

- [ ] 모든 후보를 비교했는가?
- [ ] 선택 근거와 첫 노드가 명확한가?
- [ ] 요청 원문과 범위를 유지했는가?

## Failure Policy

- 정보가 부족하면 질문하고 대기한다.
- 적합한 Workflow가 없으면 이유를 전달하고 종료한다.
- 사용자 확인 전에는 후속 노드를 실행하지 않는다.

## Exit Criteria

- 완료: Workflow와 첫 노드를 결정해 전달한다.
- 대기: 사용자 입력이나 결정이 필요하다.
- 실패: Workflow를 선택할 수 없거나 검증에 실패했다.
