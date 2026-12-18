---
name: product-aggregate-root
description: Product의 구조와 행위별 규칙을 정의한다.
---

# Product

## 책임

- 상품의 기본 정보와 판매 상태 관리
- Option 및 OptionValue 관리
- Variant 관리

## 관계

- Inventory는 재고 정합성과 예약 생명주기가 독립적이므로 Product Aggregate에 포함하지 않는다.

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
- [PRD-AGG-009] 상품 생성 성공 시 요청된 상품 정보를 가진 Product가 생성된다.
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
- [PRD-AGG-022] Variant 옵션 조합을 변경할 때는 기존 Variant를 `STOPPED`로 변경하고 변경된 조합을 가진 새로운 Variant를 추가한다.
- [PRD-AGG-023] `STOPPED` 상태의 Variant는 신규 주문과 재고 예약 대상이 될 수 없다.
- [PRD-AGG-024] Variant를 `STOPPED`로 변경해도 기존 재고 예약의 확정과 해제를 방해하지 않는다.
- [PRD-AGG-025] `STOPPED`에서 `ACTIVE`로 전환할 때 Variant의 옵션 조합과 가격 불변식을 확인한다.
- [PRD-AGG-026] `STOPPED` Product는 `ACTIVE` Variant가 하나 이상이고 Product 불변식을 만족할 때만 `ON_SALE`로 전환할 수 있다.
- [PRD-AGG-027] ACTIVE·STOPPED와 관계없이 Variant가 참조하는 OptionValue의 이름은 변경할 수 없다
- [PRD-AGG-028] 사용 중인 OptionValue가 뜻하는 선택값을 바꾸려면 새 OptionValue와 새 Variant를 생성하고 기존 Variant를 STOPPED로 전환한다.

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

### OptionValue 삭제

- PRD-AGG-018
- PRD-AGG-019

### Option 삭제

- PRD-AGG-020

### Variant 옵션 조합 변경

- PRD-AGG-021
- PRD-AGG-022

### Variant 판매 중지

- PRD-AGG-023
- PRD-AGG-024

### Variant 판매 재개

- PRD-AGG-025

### Product 판매 상태 변경

- PRD-AGG-026
