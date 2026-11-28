# AGENTS.md

## 0. Agent

### Main Agent
- [Main Agent]는 현 세션에서 수행되는 에이전트이다. 
- [Main Agent]는 워크플로우 오케스트레이션을 수행한다.

### Sub Agent

- [Sub Agent]는 SKILL들을 수행하는 에이전트이다. 
- 워크플로우의 SKILL들을 수행할 때, [Sub Agent]를 생성 후 수행한다.


## 1. workflow [workflows](.agents/workflows)
- 사용자의 자연어가 입력될 시 `.agents/log/{간단 작업명}-{세션 아이디}` 디렉토리를 생성한 후 세션 아이디를 기억합니다.
- `.agents/log/{간단 작업명}-{세션 아이디}`는 해당 워크플로우의 output들을 기록합니다.
- `{간단 작업명}-{세션 아이디}`는 디렉토리명으로 `.agents/log/{디렉토리명}/사용자요구사항.md`로 사용자의 요구사항을 파일로 저장합니다.
- 디렉토리 생성 이후 [AGENTS.md](.agents/workflows/AGENTS.md)를 읽습니다.
