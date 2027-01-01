# PR 검증과 main 이미지 발행 CI 구축 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: v1/feat/ci-task-001
- worktree: .worktree/01a2d074-fbc6-7ff1-ae3f-aae6861cbc32/task-001

## 목적

개발자가 main 대상 PR을 만들거나 커밋을 추가하면 GitHub Actions가 컴파일·전체 테스트·실행 가능한 JAR 생성과 Docker 이미지 생성을 검증한다. 개발자가 PR을 main에 머지하면 별도 CI가 실제 main 커밋을 다시 검증하고, 배포할 이미지를 저장한다.

예를 들어 main의 커밋이 `abc123…`이면 `ghcr.io/owner/ecommerce:sha-abc123…` 태그로 이미지를 발행하고, 레지스트리에 저장된 결과의 digest를 받아 `ghcr.io/owner/ecommerce@sha256:…` 참조를 Bash로 로그와 실행 요약에 출력한다. 같은 값을 job 출력에도 연결해, 추후 같은 main 워크플로에 배포 job을 붙일 때 전달할 수 있게 한다. 이번 Task에서는 CI와 이미지 발행·결과 출력까지 구현한다.

## 작업 범위

하나의 CI 기반 구축 PR로 진행한다. Docker 포장 설정, PR CI, main CI, 사용 설명을 각각 커밋으로 구성한다. 두 워크플로는 각 파일에 필요한 절차를 직접 작성한다.

| 상황 | 애플리케이션 빌드·테스트 | Docker 이미지 빌드 | 이미지 저장 | 결과 기록 |
| --- | --- | --- | --- | --- |
| main 대상 PR 생성·재개·커밋 추가 | 실행 | 앞선 빌드 성공 시 실행 | 하지 않음 | 실패 시 테스트 보고서 |
| main push, PR 머지 포함 | 실행 | 앞선 빌드 성공 시 실행 | GHCR에 push | SHA·digest·전체 이미지 참조, 실패 시 테스트 보고서 |
| 다른 브랜치 push·main 이외 대상 PR | 실행하지 않음 | 실행하지 않음 | 하지 않음 | 없음 |

### 합의한 사항과 기본값

- Java 21, 저장소 Gradle Wrapper 9.3.1을 사용한다.
- 성능 비교를 위해 제외했던 Gradle 의존성/작업 결과 캐시와 Docker 레이어 캐시를 사용한다. `setup-java`의 Gradle 캐시와 `--build-cache`, Docker BuildKit의 GitHub Actions 캐시를 구성한다. JDK와 Buildx 바이너리 캐시는 액션의 기본 동작을 사용한다.
- Gradle 설정 캐시를 강제로 끄던 옵션은 제거하고 기존 Gradle 설정을 따른다. 별도 설정 캐시 활성화, 원격 Gradle 캐시 서버 등 추가 최적화는 도입하지 않는다. 변경 범위는 앞서 성능 측정을 위해 제외한 캐시 설정으로 한정한다.
- Testcontainers가 `mysql:8.4` 컨테이너를 직접 관리한다. GitHub Actions `services`에 MySQL을 중복 정의하지 않는다.
- 애플리케이션 빌드 성공 후 이미지 빌드를 수행한다. 테스트를 제외하는 `-x test`, 실패를 무시하는 `continue-on-error`, 계속 진행하는 `--continue`는 사용하지 않는다.
- PR의 이전 실행은 같은 PR에 새 실행이 생기면 취소한다. main의 서로 다른 커밋 실행은 취소하지 않아 각각의 산출물을 남긴다.
- JAR은 Docker 빌드 입력으로 사용하고 별도 artifact로 업로드하지 않는다.
- 이미지 저장소는 GitHub와 연결하기 쉬운 GHCR을 기본안으로 사용한다. 이 기본값은 사용자에게 아직 별도로 지정받지 않은 구현 선택이며, 이 계획 승인에 포함된다.
- PR은 `contents: read`, main CI는 `contents: read`와 `packages: write`만 요청한다. PR에서 레지스트리 로그인이나 push를 수행하지 않는다.
- 실패한 Gradle 빌드의 HTML/XML 테스트 보고서는 artifact로 7일 보관한다. 이미지 정보는 JSON artifact로 저장하지 않고 Bash로 실행 로그·요약에 출력하며 job 출력에도 연결한다. 실행 로그·요약은 GitHub 실행 기록의 보존 정책을 따르며, GHCR 이미지의 보관 정책은 별개다.
- 추후 CD는 같은 main 워크플로에 배포 job을 추가하는 방향으로 확장한다. 별도 CD 워크플로에서 실행 ID로 JSON artifact를 찾는 구조는 만들지 않는다.
- 빌드별 기본 제한 시간은 job 기준 30분이다. 실제 전체 테스트 시간을 보고 조정할 수 있다.
- 이번 범위는 이미지 생성 검증까지다. 컨테이너 기동·헬스 체크, CD, 필수 검사/브랜치 보호 설정, 이미지 정리 정책은 추가하지 않는다.

## 참고 문서

| Key | 문서 또는 확인한 코드 | 적용 근거 |
| --- | --- | --- |
| A1 | `.agents/infos/architecture/architecture.md` | 코드 규칙 진입점 |
| A2 | `.agents/infos/architecture/module/architecture-directory.md` | 기존 단일 애플리케이션·도메인 구조 유지 |
| T1 | `.agents/infos/testing/test.md` | 기존 전체 단위·통합 테스트 실행 |
| T2 | `.agents/infos/architecture/tool/flyway.md` | 기존 MySQL/Flyway 통합 검증 유지 |
| B1 | `build.gradle`, `settings.gradle`, `gradle/wrapper/gradle-wrapper.properties` | Java 21, Gradle 9.3.1, Spring Boot bootJar |
| B2 | `src/test/java/com/ecommerce/project/support/MySqlDataJpaTestConfiguration.java`, `MySqlSpringBootTest.java`, `MySqlDataJpaTest.java` | Testcontainers MySQL, 테스트용 PgClient 대역 |
| B3 | `src/test/resources/application.yaml`, `README.md` | 외부 PG 실제 키 없이 자동 테스트 가능 |
| G1 | [GHCR 공식 문서](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-container-registry) | GITHUB_TOKEN 인증, 이미지 출처 연결, digest 참조 |
| G2 | [GitHub artifact 공식 문서](https://docs.github.com/en/actions/using-workflows/storing-workflow-data-as-artifacts) | 실패한 테스트 보고서 저장 |
| G3 | [job 출력 전달](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/pass-job-outputs), [실행 요약 작성](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-commands#adding-a-job-summary) | Bash 출력, 같은 워크플로의 후속 job 연결 |
| D1 | [Docker build-push-action](https://github.com/docker/build-push-action/tree/v7.4.0) | 로컬 path context, push 결과 digest, 기본 build record 업로드 제어 |
| D2 | [Docker setup-buildx-action](https://github.com/docker/setup-buildx-action/tree/v4.4.1) | Buildx 설정과 기본 바이너리 캐시 |
| D3 | [Docker GitHub Actions 캐시](https://docs.docker.com/build/cache/backends/gha/) | Docker 레이어 캐시 저장·복원 |
| J1 | [setup-java](https://github.com/actions/setup-java/tree/v6.3.0) | Temurin JDK 21 설치, Gradle/JDK 캐시 |
| V1 | [checkout v7.0.1](https://github.com/actions/checkout/releases/tag/v7.0.1), [upload-artifact v7.0.2](https://github.com/actions/upload-artifact/releases/tag/v7.0.2), [login-action v4.8.0](https://github.com/docker/login-action/releases/tag/v4.8.0) | 공식 릴리스에서 예시 버전 확인 |

현재 브랜치는 `v1/feat/ci`이며 워킹 트리는 깨끗하다. `.github` 디렉터리와 Dockerfile은 없다. 현재 bootJar 파일 이름은 기본 규칙에 의존하므로 CI와 Dockerfile에서 사용할 실행 JAR 이름을 고정한다. 도메인 코드·DB 스키마·기존 테스트 내용은 변경 대상이 아니다.

## SUB-TASK-001. 실행 JAR과 Docker 이미지 포장 정의

### 참고 문서

A1, A2, B1, D1.

### 변경 대상

- `build.gradle`
- `Dockerfile`
- `.dockerignore`

### 자세한 설명

개발자가 빌드하면 실행 가능한 Spring Boot JAR이 항상 `build/libs/app.jar`로 생성된다. Dockerfile은 그 파일만 복사한다. 이미지 안에서 Gradle이나 테스트를 다시 실행하지 않는다. 일반 plain JAR을 실행 JAR로 잘못 선택하지 않도록 wildcard 복사를 피한다.

`build.gradle`에 추가할 예시:

```groovy
tasks.named('bootJar') {
    archiveFileName = 'app.jar'
}
```

`Dockerfile` 예시:

```dockerfile
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY build/libs/app.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

`.dockerignore` 예시:

```dockerignore
**
!Dockerfile
!build/
!build/libs/
!build/libs/app.jar
```

Docker 빌드 입력은 Dockerfile과 실행 JAR로 제한한다. `build/` 전체를 제외해 JAR까지 누락하는 실수를 검증한다. 실제 키나 런타임 환경변수는 이미지에 넣지 않는다.

### Commit

- `build: 실행 JAR 이름과 Docker 이미지 빌드 정의`

## SUB-TASK-002. main 대상 PR 검증 워크플로 작성

### 참고 문서

T1, T2, B1, B2, B3, D1, D2, D3, J1, V1.

### 변경 대상

- `.github/workflows/pr-ci.yml`

### 자세한 설명

main 대상 PR의 기본 merge ref를 체크아웃해서 대상 main과 합쳐진 상태를 검증한다. 개발 브랜치 HEAD만 임의로 체크아웃하지 않는다. `pull_request` 이벤트를 사용하며 `pull_request_target`은 사용하지 않는다. PR에 새 커밋이 추가되면 같은 PR의 기존 실행을 취소한다.

빌드 실패 시 테스트 보고서를 수집하고, 이후 Docker 설정과 빌드는 수행하지 않는다. 빌드 실패 상태는 그대로 유지된다. `failure()`는 컴파일 실패처럼 보고서가 생성되지 않은 경우도 포함하므로 파일이 없을 때 보고서 업로드 자체는 경고 처리한다.

아래는 실제 파일 구성을 보여주는 구현 예시다. 구현 시 공식 action 입력과 정적 검증 결과에 맞춰 확정한다.

```yaml
name: PR CI

on:
  pull_request:
    branches: [main]
    types: [opened, synchronize, reopened, ready_for_review]

permissions:
  contents: read

concurrency:
  group: pr-ci-${{ github.event.pull_request.number }}
  cancel-in-progress: true

env:
  DOCKER_BUILD_RECORD_UPLOAD: 'false'

jobs:
  build:
    name: PR build and Docker validation
    runs-on: ubuntu-24.04
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@v7.0.1
        with:
          persist-credentials: false

      - uses: actions/setup-java@v6.3.0
        with:
          distribution: temurin
          java-version: '21'
          cache: gradle

      - name: Verify Docker availability
        run: docker info

      - name: Build and test
        id: gradle
        run: bash gradlew clean build --no-daemon --build-cache --console=plain

      - name: Upload failed test reports
        if: ${{ failure() && steps.gradle.outcome == 'failure' }}
        uses: actions/upload-artifact@v7.0.2
        with:
          name: pr-test-reports-${{ github.run_id }}-${{ github.run_attempt }}
          path: |
            build/reports/tests/test/
            build/test-results/test/
          if-no-files-found: warn
          retention-days: 7

      - uses: docker/setup-buildx-action@v4.4.1

      - name: Validate Docker image build
        uses: docker/build-push-action@v7.4.0
        with:
          context: .
          file: Dockerfile
          platforms: linux/amd64
          push: false
          pull: true
          cache-from: type=gha,scope=ecommerce
          cache-to: type=gha,scope=ecommerce,mode=max
```

`context: .`로 앞 단계가 만든 로컬 JAR을 사용한다. action의 기본 Git context를 사용하면 빌드 중 생성한 JAR이 포함되지 않을 수 있다. `setup-java`의 `cache: gradle`로 Gradle 캐시를 저장·복원하고 `--build-cache`로 캐시 가능한 작업 결과를 재사용한다. 같은 캐시를 중복 관리하는 `setup-gradle`이나 별도 `actions/cache`는 추가하지 않는다. Docker 캐시는 `cache-from`으로 읽고 `cache-to`로 저장하며 GitHub의 브랜치별 캐시 접근 규칙을 따른다. Buildx 바이너리 캐시는 기본값을 사용한다. Docker build record artifact 업로드 제외는 기존 산출물 정책에 따라 유지한다.

성공한 실행의 단계별 시간은 GitHub Actions 화면에서 확인한다. 테스트용 실제 PG 키나 DB 비밀번호를 새 GitHub secret으로 요구하지 않는다.

### Commit

- `ci: main 대상 PR 빌드와 Docker 이미지 검증 추가`

## SUB-TASK-003. main 검증과 SHA·digest 기반 이미지 발행

### 참고 문서

T1, T2, B1, B2, B3, G1, G2, G3, D1, D2, D3, J1, V1.

### 변경 대상

- `.github/workflows/main-ci.yml`

### 자세한 설명

main에 push된 정확한 커밋을 다시 빌드·테스트한다. `push.branches: [main]`은 PR 머지뿐 아니라 main 직접 push에도 실행된다. 머지된 PR의 `pull_request.closed` 이벤트를 중복 등록하지 않는다.

검증 성공 후에만 GHCR에 로그인하고 이미지를 빌드·push한다. 이미지 이름은 저장소 경로를 소문자로 정규화하고, 태그에는 축약하지 않은 전체 커밋 SHA를 사용한다. SHA 태그는 코드 출처를 찾기 위한 이름이며 재실행 시 다른 이미지를 가리킬 수 있다. 배포 대상은 push action이 반환한 digest로 고정한다. 로컬 image ID나 커밋 SHA를 digest 대신 사용하지 않는다.

아래 예시는 PR 파일과 독립적으로 읽고 수정할 수 있도록 공통 절차를 직접 작성한다.

```yaml
name: Main CI

on:
  push:
    branches: [main]

permissions:
  contents: read
  packages: write

env:
  DOCKER_BUILD_RECORD_UPLOAD: 'false'

jobs:
  build-and-publish:
    name: Main build and image publication
    runs-on: ubuntu-24.04
    timeout-minutes: 30
    outputs:
      commit_sha: ${{ steps.identity.outputs.commit_sha }}
      image_tag: ${{ steps.identity.outputs.image_tag }}
      image_digest: ${{ steps.identity.outputs.image_digest }}
      image_ref: ${{ steps.identity.outputs.image_ref }}
    steps:
      - uses: actions/checkout@v7.0.1
        with:
          persist-credentials: false

      - uses: actions/setup-java@v6.3.0
        with:
          distribution: temurin
          java-version: '21'
          cache: gradle

      - name: Verify Docker availability
        run: docker info

      - name: Build and test
        id: gradle
        run: bash gradlew clean build --no-daemon --build-cache --console=plain

      - name: Upload failed test reports
        if: ${{ failure() && steps.gradle.outcome == 'failure' }}
        uses: actions/upload-artifact@v7.0.2
        with:
          name: main-test-reports-${{ github.run_id }}-${{ github.run_attempt }}
          path: |
            build/reports/tests/test/
            build/test-results/test/
          if-no-files-found: warn
          retention-days: 7

      - uses: docker/setup-buildx-action@v4.4.1

      - name: Define image name
        id: image
        shell: bash
        run: |
          image_name="ghcr.io/${GITHUB_REPOSITORY,,}"
          echo "name=$image_name" >> "$GITHUB_OUTPUT"
          echo "tag=$image_name:sha-$GITHUB_SHA" >> "$GITHUB_OUTPUT"

      - name: Log in to GHCR
        uses: docker/login-action@v4.8.0
        with:
          registry: ghcr.io
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}

      - name: Build and push image
        id: push
        uses: docker/build-push-action@v7.4.0
        with:
          context: .
          file: Dockerfile
          platforms: linux/amd64
          push: true
          pull: true
          cache-from: type=gha,scope=ecommerce
          cache-to: type=gha,scope=ecommerce,mode=max
          tags: ${{ steps.image.outputs.tag }}
          labels: |
            org.opencontainers.image.source=${{ github.server_url }}/${{ github.repository }}
            org.opencontainers.image.revision=${{ github.sha }}

      - name: Print image identity
        id: identity
        shell: bash
        env:
          IMAGE_NAME: ${{ steps.image.outputs.name }}
          IMAGE_TAG: ${{ steps.image.outputs.tag }}
          IMAGE_DIGEST: ${{ steps.push.outputs.digest }}
        run: |
          if [[ ! "$IMAGE_DIGEST" =~ ^sha256:[0-9a-f]{64}$ ]]; then
            printf '%s\n' 'Registry digest is missing or invalid' >&2
            exit 1
          fi

          image_ref="$IMAGE_NAME@$IMAGE_DIGEST"
          {
            printf 'commit_sha=%s\n' "$GITHUB_SHA"
            printf 'image_tag=%s\n' "$IMAGE_TAG"
            printf 'image_digest=%s\n' "$IMAGE_DIGEST"
            printf 'image_ref=%s\n' "$image_ref"
          } >> "$GITHUB_OUTPUT"

          {
            printf '### Published image\n\n'
            printf '| Field | Value |\n| --- | --- |\n'
            printf '| Commit SHA | `%s` |\n' "$GITHUB_SHA"
            printf '| Image tag | `%s` |\n' "$IMAGE_TAG"
            printf '| Image digest | `%s` |\n' "$IMAGE_DIGEST"
            printf '| Image reference | `%s` |\n' "$image_ref"
            printf '| CI run ID | `%s` |\n' "$GITHUB_RUN_ID"
            printf '| Run attempt | `%s` |\n' "$GITHUB_RUN_ATTEMPT"
          } | tee -a "$GITHUB_STEP_SUMMARY"
```

출력 예시에서는 실제 긴 식별자 대신 `…`를 표시한다. 실제 로그·실행 요약·job 출력에는 생략 없는 값이 기록되어야 한다.

```text
Commit SHA: abc123…
Image tag: ghcr.io/owner/ecommerce:sha-abc123…
Image digest: sha256:0123…
Image reference: ghcr.io/owner/ecommerce@sha256:0123…
CI run ID: 123456789
Run attempt: 1
```

동일 커밋을 재실행해도 각 실행의 run ID·attempt와 해당 digest를 로그·실행 요약에서 확인할 수 있다. 로그·실행 요약과 job 출력에 같은 이미지 정보가 기록되어야 한다. job 출력은 파일 보관소가 아니라 같은 워크플로의 후속 job에 값을 전달하는 기능이다. 추후 배포 job은 `needs: build-and-publish`와 `needs.build-and-publish.outputs.image_ref`로 검증·발행한 이미지를 직접 받아 사용할 수 있다. 이번 Task에서는 배포 job을 추가하지 않는다.

GHCR 기본 제공 `GITHUB_TOKEN`을 사용하므로 별도 PAT를 기본 요구하지 않는다. 저장소/조직 정책이 package 쓰기를 허용하는지, 같은 이름의 기존 package가 있다면 저장소 접근이 연결되어 있는지 확인한다. 권한 문제가 있으면 검증 결과를 실패로 보고하며 임의로 권한을 변경하지 않는다.

이미지 push 후 digest 검증이나 결과 출력이 실패하면 실행은 실패로 남는다. 레지스트리에 이미 생성된 이미지를 자동 삭제하거나 해당 실행을 배포 성공으로 간주하지 않는다. 실제 외부 발행 검증은 사용자가 main에 머지해 워크플로가 실행될 때 확인하며, 구현 세션에서 임의로 main에 머지하거나 이미지를 수동 발행하지 않는다.

### Commit

- `ci: main 검증 후 GHCR 이미지 발행과 Bash 결과 출력 추가`

## SUB-TASK-004. 사용 방법과 검증 기준 문서화

### 참고 문서

T1, G1, G2, G3, D1, D3, J1.

### 변경 대상

- `README.md`

### 자세한 설명

CI의 두 진입점, 단계별 검증 범위, Gradle·Docker 캐시 사용, 테스트 보고서 경로와 보관 기간, GHCR 이미지 이름, SHA 태그와 digest의 역할, Bash 실행 로그·요약과 job 출력 확인 방법을 설명한다. 캐시가 없어도 빌드가 정상 수행되며 캐시 가능한 테스트 작업 결과도 재사용될 수 있음을 설명한다. JSON artifact는 만들지 않으며 추후 같은 main 워크플로에 배포 job을 연결할 수 있음을 설명한다. CD와 브랜치 보호 설정은 이번 범위에 포함되지 않음을 명시한다. 기존 PG 연동 설명과 자동 테스트 방법은 유지한다.

로컬 재현 예시:

```bash
bash gradlew clean build --no-daemon --build-cache --console=plain
docker build --pull -t ecommerce:ci-local .
```

두 명령은 각각 실행한다. 앞선 Gradle 명령이 성공한 뒤 Docker 명령을 실행한다. Docker가 준비된 환경에서 전체 테스트를 빌드 대상에 포함하며 Docker를 사용할 수 없다는 이유로 MySQL 테스트를 제외하지 않는다. 로컬 Docker 명령은 로컬 캐시를 사용하며 GitHub Actions 캐시 저장·복원은 CI action 설정에서 수행한다.

검증은 다음 범위로 수행한다.

1. 계획은 저장소의 TaskPlan 파서로 읽을 수 있어야 한다. 예시 YAML은 파싱하고 포함된 Bash 명령은 `bash -n`으로 구문 검사한다. Python은 계획 검증 도구로 사용할 수 있지만 CI에 Python 스크립트를 추가하지 않는다.
2. 구현 단계에서는 actionlint 또는 동등한 도구로 실제 워크플로의 이벤트·표현식·step 구성을 정적으로 검증한다. 도구가 없다면 설치 가능 여부를 확인하고, 수행하지 못한 검증을 명시한다.
3. 기존 전체 테스트와 빌드의 최종 판정은 Review 실행기를 따른다. 구현 담당자는 필요한 검증을 수행하고 Review와 동일한 무거운 검증을 이유 없이 반복하지 않는다.
4. Docker가 있는 환경에서 실제 Dockerfile 빌드가 성공하고 실행 JAR이 이미지에 들어가는지 확인한다. 이미지 정상 기동·헬스 체크는 이번 판정 범위가 아니다.
5. 이벤트/실패/캐시/산출물 조건은 아래 표로 검토한다. 조건을 확인하려고 영구적인 가짜 실패 테스트를 추가하지 않는다. 실제 GitHub 실행이 필요한 항목은 미실행으로 구분하고 최초 PR·main 실행에서 확인한다.

| 검증 상황 | 기대 결과 |
| --- | --- |
| main 대상 PR, 모든 테스트 성공 | 실행 JAR과 Docker 이미지 생성 성공, 레지스트리 push 없음 |
| Gradle 컴파일 또는 테스트 실패 | CI 실패, Docker 빌드·push 생략, 생성된 테스트 보고서만 업로드 |
| Dockerfile 또는 JAR 경로 오류 | Docker 단계 실패, main 이미지 정보를 성공 결과로 출력하지 않음 |
| 같은 PR에 새 커밋 추가 | 이전 진행 중 실행 취소, 새 커밋 검증 |
| main에 두 커밋 연속 반영 | 서로 다른 커밋 검증을 취소하지 않음 |
| main 빌드·push 성공 | 전체 SHA 태그, 유효한 registry digest, 일치하는 로그·실행 요약·job 출력 |
| digest 출력 누락 | 결과 출력 단계 실패, 빈 image_ref를 job 출력으로 전달하지 않음 |
| 같은 main SHA 재실행 | 각 실행 로그·요약에 해당 run ID·attempt와 digest 출력 |
| 캐시를 사용할 수 있는 실행 | Gradle 캐시 저장·복원 및 캐시 가능한 작업 결과 재사용, Docker 레이어 캐시 저장·복원 |
| 캐시가 없는 최초 실행 | 기존 캐시 없이 빌드·검증 완료 후 재사용 가능한 캐시 저장 |
| 일반 실행 | JAR·이미지 정보 JSON·Docker build record artifact 업로드 없음 |

### Commit

- `docs: CI 실행 흐름과 이미지 산출물 확인 방법 문서화`

## 최종 검증 조건

- [ ] `pr-ci.yml`과 `main-ci.yml`이 분리되어 있으며 각 파일에 절차를 직접 작성했다.
- [ ] PR CI는 main 대상 PR만 검증하고 registry 로그인·push를 하지 않는다.
- [ ] main CI는 main push 커밋으로 전체 테스트와 실행 JAR 생성을 완료한 뒤 GHCR에 push한다.
- [ ] 두 CI 모두 Java 21·Gradle Wrapper를 사용하고 기존 Testcontainers MySQL 테스트를 포함한다.
- [ ] Dockerfile은 `build/libs/app.jar`만 복사하고 Gradle 빌드를 중복 수행하지 않는다.
- [ ] 애플리케이션 빌드 실패 시 Docker 빌드·push가 실행되지 않으며 CI는 실패로 남는다.
- [ ] 실패한 빌드의 테스트 보고서는 artifact로 7일 보관한다.
- [ ] main push 결과의 SHA·digest·image_ref와 실행 ID·재실행 번호를 Bash로 로그·실행 요약에 출력한다.
- [ ] SHA·이미지 태그·digest·image_ref를 job 출력에 연결하고 JSON artifact와 CI용 Python 스크립트를 추가하지 않는다.
- [ ] SHA는 전체 커밋 SHA이며 digest는 레지스트리 push 결과에서 가져온다.
- [ ] 성능 측정을 위해 제외했던 Gradle·Docker 캐시를 사용하며 추가 최적화나 JAR artifact 업로드는 도입하지 않는다.
- [ ] 정적 검사, 가능한 Docker 검증, Review 실행기의 전체 테스트·빌드 판정을 기록한다.
- [ ] GitHub에서만 검증할 수 있는 PR 이벤트·GHCR push·artifact 업로드는 실제 확인 전까지 미검증으로 표시한다.
- [ ] main 대상 PR 머지는 사람이 수행하고 CD는 추가하지 않는다.
