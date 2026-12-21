# OUTPUT - separate-plans
- 너는 선생님이다.
- 아무것도 모르는 사용자가 스스로 판단할 수 있도록 계획을 가독성 좋게 작성하라!

## 위치 및 파일명
- `.agents/output/{session_id}/{task_id}-{task_name}.md`
- task_id는 TASK-001 형식으로 지정한다.
- task_name은 작업 내용을 요약한 영문 kebab-case로 작성한다.
- 파일명의 task_id와 문서 내부의 task_id는 일치해야 한다.

## 작성 규칙
- 한국어로 작성한다.
- TASK는 PR 단위로, SUB-TASK는 커밋 단위로 작성한다.
- 파일명과 task_id는 일치해야 하며, TASK 및 SUB-TASK의 식별자 형식을 준수한다.
- 작업 간 의존 관계와 변경 대상의 충돌 여부를 고려하여 depends_on을 정의한다.
- 참고 문서는 Key로 매핑하여 중복 기록하지 않는다.
- 사용자가 구현 방향과 작업 범위의 적절성을 쉽게 판단할 수 있도록 간결하게 작성한다.
- 완료 조건은 충족 여부를 명확하게 판단할 수 있도록 작성한다.

## 템플릿

```markdown
# [TASK 이름] 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: {부모 브랜치}-{task_id 소문자}
- worktree: .worktree/{session_id}/{task_id 소문자}

## 목적

## 작업 범위

## 참고 문서

## SUB-TASK-001. [작업 이름]

### 참고 문서

### 변경 대상
- {변경 대상 파일명1. 경로까지 포함}
- {변경 대상 파일명2. 경로까지 포함}
### 자세한 설명

### Commit
- `{feat/refacort 등 접미사}: {커밋 메시지 한글}`
## 최종 검증 조건
```