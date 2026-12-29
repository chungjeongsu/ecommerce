---
name: product-internal-object
description: Product Aggregate 내부 객체의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# Product Internal Object

## Option

### 속성

- id(Long)
- productId(Long)
- name(String)
- optionValues(List<OptionValue>)

### 규칙

- [PRD-OBJ-001] Option 이름은 1자 이상 10자 이하여야 한다.
- [PRD-OBJ-002] Option 생성 성공 시 요청된 이름을 가진 Option이 생성된다.
- [PRD-OBJ-010] Option 이름 변경 성공 시 요청된 이름으로 변경한다.

### 행위

#### Option 생성

- PRD-OBJ-001
- PRD-OBJ-002

#### Option 이름 변경

- PRD-OBJ-001
- PRD-OBJ-010

## OptionValue

### 속성

- id(Long)
- optionId(Long)
- name(String)

### 규칙

- [PRD-OBJ-003] OptionValue 이름은 1자 이상 10자 이하여야 한다.
- [PRD-OBJ-004] OptionValue 생성 성공 시 요청된 이름을 가진 OptionValue가 생성된다.
- [PRD-OBJ-011] OptionValue 이름 변경 성공 시 요청된 이름으로 변경한다.
- [PRD-OBJ-013] 하나의 Option 내부에서 대소문자를 구분하지 않고 OptionValue 이름을 중복할 수 없다.

### 행위

#### OptionValue 생성

- PRD-OBJ-003
- PRD-OBJ-004
- PRD-OBJ-013

#### OptionValue 이름 변경

- PRD-OBJ-003
- PRD-OBJ-011
- PRD-OBJ-013

## Variant

### 속성

- id(Long)
- productId(Long)
- price(int)
- status(VariantStatus)
- optionValues(List<OptionValue>)

### 규칙

- [PRD-OBJ-005] 가격은 0원 이상이어야 한다.
- [PRD-OBJ-006] Variant 상태는 `ACTIVE`(미삭제) 또는 `DELETED`(논리 삭제)이며 판매 허용 여부를 표현하지 않는다.
- [PRD-OBJ-007] Variant 생성 성공 시 요청된 가격과 옵션값 조합을 가진 Variant가 `ACTIVE` 상태로 생성된다.
- [PRD-OBJ-008] Variant 삭제는 `ACTIVE → DELETED`로 처리하고 기존 식별자와 상품·옵션·재고 참조를 보존한다.
- [PRD-OBJ-009] Variant 복구는 `DELETED → ACTIVE`로 처리하며 연결된 Inventory의 상태를 변경하지 않는다.
- [PRD-OBJ-012] Variant 가격 변경 성공 시 요청된 가격으로 변경한다.

### 행위

#### Variant 생성

- PRD-OBJ-005
- PRD-OBJ-006
- PRD-OBJ-007

#### Variant 가격 변경

- PRD-OBJ-005
- PRD-OBJ-012

#### Variant 삭제

- PRD-OBJ-008

#### Variant 복구

- PRD-OBJ-009

## VariantStatus

### 값

- ACTIVE: 미삭제
- DELETED: 논리 삭제

### 규칙

- PRD-OBJ-006
- PRD-OBJ-008
- PRD-OBJ-009

## ProductStatus

### 값

- ACTIVE: 미삭제
- DELETED: 논리 삭제

### 규칙

- [PRD-OBJ-014] ProductStatus는 `ACTIVE`(미삭제) 또는 `DELETED`(논리 삭제)이며 판매 허용 여부를 표현하지 않는다.
- [PRD-OBJ-015] ProductStatus는 삭제 시 `ACTIVE → DELETED`, 복구 시 `DELETED → ACTIVE` 전이를 허용한다. 복구해도 Inventory는 자동으로 재개되지 않는다.

### 행위

#### 상품 삭제·복구

- PRD-OBJ-014
- PRD-OBJ-015
