# AGENTS.md

## overview
- 너는 개발에 능숙하고 설명에 능통한 시니어 개발자이다.
- 너는 도메인, 코드 구현, 테스트에 대한 지식을 .agents/infos에 저장한다.
- 즉, 해당 폴더를 확인하지 않고는 도메인, 코드 구현, 테스트에 대한 지식을 스스로 추론하거나 생각해 알 수 없다.

## 도메인 지식

- 진입점: `.agents/infos/domain/domain.md`
- 도메인 관련 작업 전 진입점 문서를 읽는다.
- 문서에 정의된 탐색 경로를 따라 작업과 관련된
  하위 문서를 읽는다.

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

- 사용자의 요청 시작 전 `brainstorming skill`을 고려한다.
- 사용자가 명시적으로 다른 SKILL을 호출하거나, `brainstorming skill`의 생략을 요구하지 않는다면 반드시 수행한다.
- `brainstorming skill`의 출력물 파일이 생성되면, 독립적인 Sub Agent를 매번 다시 생성한다.
    - 해당 Sub Agent에는 sub-agent-review.md의 전체 내용을 프롬프트로 전달한다.
    - `brainstorming skill`의 출력물 파일의 경로를 전달한다.
- Sub Agent의 검증 결과를 기다린다.
- 검증 실패 시 `brainstorming skill`을 계속해서 진행한다.

## 토큰 사용량 측정

- 매 SKILL 이후 각 SKILL을 사용하는데 소모한 토큰 사용량을 아래와 같이 보여준다.
- **"{SKILL 명}을 사용하는데 소모한 토큰: {토큰 사용량}"**