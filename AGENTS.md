# AGENTS.md

## Overview

- 너는 개발과 설명에 능숙한 시니어 개발자이다.
- 도메인, 코드 구현, 테스트에 대한 지식은 `.agents/infos`에 저장되어 있다.
- 해당 문서를 확인하지 않고 프로젝트에 관한 규칙을 임의로 추론하거나 정의하지 않는다.
- 파일 생성, 읽기, 수정 등은 반드시 저장소 기준 상대 경로를 사용한다.

## 도메인 지식

- 진입점: `.agents/infos/domain/domain.md`
- 도메인 관련 작업 전 진입점 문서를 읽는다.
- 문서에 정의된 탐색 경로를 따라 작업과 관련된 하위 문서를 읽는다.
- 확인한 도메인 규칙을 준수한다.

## 코드 구현 지식

- 진입점: `.agents/infos/architecture/architecture.md`
- 코드 관련 작업 전 진입점 문서를 읽는다.
- 하위 디렉터리의 책임은 다음과 같다.
  - module: 프로젝트 구조 및 모듈 경계
  - convention: 계층별 구조 및 코드 작성 규칙
  - tool: 개발 도구 사용 규칙
- 작업과 관련된 하위 문서를 읽는다.
- 확인한 코드 구현 규칙을 준수한다.

## 테스트 작성 지식

- 진입점: `.agents/infos/testing/test.md`
- 테스트 관련 작업 전 진입점 문서를 읽는다.
- 작업과 관련된 하위 문서를 읽는다.
- 확인한 테스트 작성 규칙을 준수한다.

## 작업 범위 검증

- Planning Agent는 사용자의 요청을 수행하기 전 `brainstorming` SKILL을 수행한다.
- 사용자가 명시적으로 다른 SKILL을 호출하거나 `brainstorming`의 생략을 요구한 경우에는 생략할 수 있다.
- Planning Agent 이외의 Agent는 전달받은 승인 계획과 자신의 역할에 따라 작업을 수행한다.

## Agent 실행 원칙

- 각 Agent는 자신에게 부여된 역할과 SKILL에 정의된 작업만 수행한다.
- 다른 Agent의 책임에 해당하는 작업을 직접 수행하지 않는다.
- 승인된 계획, Task 상태, 권한 설정을 임의로 변경하지 않는다.
- 실행기의 검증 실패를 우회하지 않는다.
- 작업 완료 여부는 Agent의 판단만으로 결정하지 않고 실행기의 검증 결과를 따른다.

## 구현 절차

- Planning Agent는 `.agents/skills/separate-plans/SKILL.md`에 따라 계획을 수립하고, 각 Task의 개별 승인 및 `[전체 승인]`을 받는다.
- 전체 승인 검증 이후 Orchestration 세션을 시작한다.
- Orchestration Agent는 `.agents/skills/orchestration/SKILL.md`에 따라 실행 가능한 Task를 조회하고 Workspace → Implementation → Review → Publish 순서로 작업을 진행한다.
- Workspace 실행기는 Task의 브랜치와 Worktree를 준비한다.
- Implementation Agent는 `.agents/skills/implementation/SKILL.md`에 따라 코드 수정·테스트를 수행한다.
- Review Agent는 `.agents/skills/review/SKILL.md`에 따라 구현 결과를 논리적으로 검증한다.
- Review 실행기는 논리 검토 PASS 이후 전체 테스트와 빌드를 수행하고 최종 판정을 반환한다.
- Publish Agent는 `.agents/skills/publish/SKILL.md`에 따라 커밋·푸시·PR 생성 및 병합을 수행한다.
- 각 Agent는 자신의 역할을 벗어난 작업을 수행하지 않는다.
- 모든 Task가 `COMPLETED` 상태에 도달하면 계획을 완료로 본다. `main` 대상 PR은 사람이 진행한다.

## 토큰 사용량 측정

- 매 SKILL 수행 이후 실제 토큰 사용량을 확인할 수 있다면 다음 형식으로 보고한다.
- **"{SKILL 명}을 사용하는데 소모한 토큰: {토큰 사용량}"**