---
name: product-aggregate-root
description: Product의 구조와 행위별 규칙을 정의한다.
---

# Product

## 책임

- 상품의 기본 정보와 논리 삭제·복구 관리
- Option 및 OptionValue 관리
- Variant의 옵션 조합·가격과 논리 삭제·복구 관리

## 관계

- Inventory는 Variant별 판매 시작·중지, 수량과 예약 생명주기를 관리하는 별도 Aggregate다. Product는 상품 정보와 Variant의 옵션 조합·가격을 관리한다.
- Variant와 Inventory는 1:1로 연결하며, Inventory가 생성되기 전에도 Variant는 존재할 수 있다.

## 속성

- id(Long)
- sellerId(Long)
- name(String)
- description(String)
- status(ProductStatus)
- options(List<Option>)
- variants(List<Variant>)

## 규칙

- [PRD-AGG-001] 상품명은 필수이며 비어 있거나 공백일 수 없다.
- [PRD-AGG-002] 상품명은 3자 이상 12자 이하여야 한다.
- [PRD-AGG-003] 상품명과 설명의 앞뒤 공백을 제거한다.
- [PRD-AGG-004] 상품 설명은 선택 입력이다.
- [PRD-AGG-005] 상품 설명을 입력하면 비어 있거나 공백일 수 없으며 최대 100자여야 한다.
- [PRD-AGG-006] Product 내부에서 Option 이름은 대소문자를 구분하지 않고 중복될 수 없다.
- [PRD-AGG-007] 모든 Option은 하나 이상의 OptionValue를 가져야 한다.
- [PRD-AGG-008] Variant가 존재하면 새로운 Option을 직접 추가할 수 없다.
- [PRD-AGG-009] 상품 생성 성공 시 요청된 상품 정보를 가진 Product가 미삭제 상태인 `ACTIVE`로 생성된다.
- [PRD-AGG-010] 상품명 변경 성공 시 요청된 상품명으로 변경한다.
- [PRD-AGG-011] 상품 설명 변경 성공 시 요청된 상품 설명으로 변경한다.
- [PRD-AGG-012] Option 추가 성공 시 해당 Option을 Product의 options에 포함한다.
- [PRD-AGG-013] Option 이름 변경 성공 시 대상 Option의 이름을 변경한다.
- [PRD-AGG-014] Variant는 Product의 모든 Option에서 각각 하나의 OptionValue를 포함해야 한다.
- [PRD-AGG-015] 하나의 Variant에 동일한 Option의 OptionValue를 중복해서 포함할 수 없다.
- [PRD-AGG-016] 동일한 OptionValue 조합을 가진 Variant를 중복해서 등록할 수 없다.
- [PRD-AGG-017] 기존 Option에는 새로운 OptionValue를 추가할 수 있으며, 새 OptionValue를 사용하는 Variant는 별도로 생성한다.
- [PRD-AGG-018] 사용 중이거나 주문 이력이 있는 OptionValue는 삭제할 수 없다.
- [PRD-AGG-019] 어떤 Variant에서도 사용하지 않고 이력도 없는 OptionValue는 삭제할 수 있다.
- [PRD-AGG-020] OptionValue가 모두 삭제되고 어떤 Variant에서도 사용하지 않으며 이력도 없는 Option은 삭제할 수 있다.
- [PRD-AGG-021] 예약 중이거나 주문 이력이 있는 Variant의 옵션 조합은 변경할 수 없다.
- [PRD-AGG-022] 옵션 조합 변경은 변경된 조합을 가진 새로운 Variant를 추가하는 방식으로 처리한다. 기존 Variant와 연결된 Inventory의 식별 관계는 유지한다.
- [PRD-AGG-026] Product 복구는 `DELETED → ACTIVE` 전환이며 Product 불변식을 만족해야 한다. Variant의 복구나 Inventory의 판매 재개를 자동으로 수행하지 않는다.
- [PRD-AGG-027] Variant가 참조하는 OptionValue의 이름은 변경할 수 없다.
- [PRD-AGG-028] 사용 중인 OptionValue가 뜻하는 선택값을 바꾸려면 새 OptionValue와 새 Variant를 생성한다. 기존 Variant의 판매를 중지하려면 연결된 Inventory를 마감하며, 기존 주문·예약·재고 이력을 보존한다.

- [PRD-AGG-029] ProductStatus와 VariantStatus는 삭제 여부만 표현하며, 신규 판매 접수 여부는 연결된 Inventory가 관리한다. `ACTIVE`는 판매 중을 의미하지 않는다.
- [PRD-AGG-030] Product가 `DELETED`이면 하위 Variant의 상태와 무관하게 신규 상품 이용·변경을 거절한다. 삭제된 Product 자체의 복구와 기존 이력 조회는 별도 흐름으로 허용한다. 하위 Variant 복구는 Product를 먼저 복구한 뒤 수행한다.
- [PRD-AGG-031] Product 삭제는 Product만 `DELETED`로 전환한다. 하위 Variant의 개별 삭제 상태를 덮어쓰지 않으며, 복구 시에도 유지한다.
- [PRD-AGG-032] Variant 복구는 상위 Product가 `ACTIVE`인 경우에만 허용하며, 옵션 조합과 가격 등 불변식을 확인한 뒤 해당 Variant만 `ACTIVE`로 전환한다.
- [PRD-AGG-033] 논리 삭제 후에도 상품·Variant의 식별자, 옵션 조합과 기존 참조를 보존한다. 삭제된 Variant가 사용하는 OptionValue도 사용 중인 것으로 취급한다.

## 행위

### 상품 생성

- PRD-AGG-001
- PRD-AGG-002
- PRD-AGG-003
- PRD-AGG-004
- PRD-AGG-005
- PRD-AGG-009

### 상품명 변경

- PRD-AGG-001
- PRD-AGG-002
- PRD-AGG-003
- PRD-AGG-010

### 상품 설명 변경

- PRD-AGG-003
- PRD-AGG-004
- PRD-AGG-005
- PRD-AGG-011

### Option 추가

- PRD-AGG-006
- PRD-AGG-007
- PRD-AGG-008
- PRD-AGG-012

### Option 이름 변경

- PRD-AGG-006
- PRD-AGG-013

### Variant 생성

- PRD-AGG-014
- PRD-AGG-015
- PRD-AGG-016

### OptionValue 추가

- PRD-AGG-017

### OptionValue 이름 변경

- PRD-AGG-027
- PRD-AGG-028

### OptionValue 삭제

- PRD-AGG-018
- PRD-AGG-019

### Option 삭제

- PRD-AGG-020

### Variant 옵션 조합 변경

- PRD-AGG-021
- PRD-AGG-022
- PRD-AGG-028

### Product 삭제

- PRD-AGG-029
- PRD-AGG-030
- PRD-AGG-031
- PRD-AGG-033

### Product 복구

- PRD-AGG-026
- PRD-AGG-031

### Variant 삭제

- PRD-AGG-029
- PRD-AGG-033

### Variant 복구

- PRD-AGG-032
- PRD-AGG-033
