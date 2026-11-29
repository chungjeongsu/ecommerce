---
name: workflow
description: Agent가 워크플로우 수행에 대한 지침을 제공합니다.
agent: [Main Agent]
---

# Workflow

## Steps

### 1. 모든 [.agents/workflows/*.md] 내부 frontmatter의 name과 description을 읽습니다.
- Verification Gate
  - [ ] 모든 frontmatter의 name과 description을 확인했는가?
### 2. 사용자 자연어 목적에 따른 적용할 수 있는 워크플로우들을 선택합니다.
- Verification Gate
  - [ ] 사용자 자연어를 기반으로 목적을 파악했는가?
  - [ ] 사용자 목적과 모든 workflow의 이름, 설명을 비교해 보았는가?
### 3. 사용자에게 질의하여 명확한 워크플로우 선택을 입력받습니다.
- Verification Gate
  - [ ] 선택된 워크플로우가 여러개라면 사용자에게 질의했는가?
  - [ ] 선택된 워크플로우를 모두 포함하여 사용자에게 질의했는가?
### 4. 사용자가 선택한 워크플로우 지침을 아래 [워크플로우 경로]를 따라 읽고 수행합니다.
- Verification Gate
  - [ ] 사용자가 선택한 워크플로우와 수행하려하는 워크플로우가 같은가?
  - [ ] 해당 세션 아이디를 기억하고 있는가?

## 워크플로우 경로
- [bug-fix.md](bug-fix.md)
- [domain-change.md](domain-change.md)
- [feature-development.md](feature-development.md)
- [refactoring.md](refactoring.md)