#!/usr/bin/env bash

set -euo pipefail

BRANCH="${1:-}"


# 오류 처리
fail() {
    echo "[ERROR] $1" >&2
    exit 1
}


# 브랜치명 검증
validate_branch() {
    if [[ -z "$BRANCH" ]]; then
        fail "브랜치명이 필요합니다."
    fi

    if [[ "$BRANCH" == "main" ]]; then
        fail "main은 작업 브랜치로 사용할 수 없습니다."
    fi

    if ! git check-ref-format --branch "$BRANCH" >/dev/null; then
        fail "유효하지 않은 브랜치명입니다."
    fi
}


# 작업 환경 검증
validate_workspace() {
    if ! git rev-parse --show-toplevel >/dev/null 2>&1; then
        fail "Git 저장소가 아닙니다."
    fi

    if [[ -n "$(git status --porcelain)" ]]; then
        fail "커밋되지 않은 변경사항이 존재합니다."
    fi
}


# 원격 main과 로컬 main 동기화
sync_main() {
    git fetch origin
    git switch main
    git merge --ff-only origin/main

    if [[ "$(git rev-parse main)" != "$(git rev-parse origin/main)" ]]; then
        fail "로컬 main과 원격 main이 일치하지 않습니다."
    fi
}


# 작업 브랜치 생성 또는 전환
checkout_branch() {
    if git show-ref --verify --quiet "refs/heads/$BRANCH"; then
        git switch "$BRANCH"

    elif git show-ref --verify --quiet "refs/remotes/origin/$BRANCH"; then
        fail "원격에만 존재하는 브랜치입니다."

    else
        git switch -c "$BRANCH"
    fi
}


# 작업 결과 검증
verify_checkout() {
    if [[ "$(git branch --show-current)" != "$BRANCH" ]]; then
        fail "작업 브랜치가 일치하지 않습니다."
    fi
}


# 실행 결과 출력
print_result() {
    echo "status=SUCCESS"
    echo "branch=$BRANCH"
    echo "main_commit=$(git rev-parse main)"
    echo "head_commit=$(git rev-parse HEAD)"
}


# 실행 흐름
main() {
    validate_branch
    validate_workspace
    sync_main
    checkout_branch
    verify_checkout
    print_result
}

main