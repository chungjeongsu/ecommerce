import re
import subprocess
import sys
import os
from pathlib import Path


def git(*args):
    result = subprocess.run(
        ["git", *args],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace"
    )

    if result.returncode != 0:
        raise RuntimeError(result.stderr.strip())

    return result.stdout.strip()


# 저장소 및 변경사항 확인
def check_repository():
    root = git("rev-parse", "--show-toplevel")
    os.chdir(root)

    print("[Branch]")
    print(git("branch", "--show-current"))

    print("[Status]")
    print(git("status", "--short"))

    print("[Diff]")
    print(git("diff", "HEAD"))

    if git("diff", "--cached", "--name-only"):
        raise ValueError("기존 staged 변경사항이 존재합니다.")


# 커밋 메시지 검증
def validate_message(message):
    pattern = r"(feat|fix|refactor|test|docs|chore|build|ci|perf): .+"

    if not re.fullmatch(pattern, message):
        raise ValueError("잘못된 커밋 메시지 형식")

    if not re.search(r"[가-힣]", message):
        raise ValueError("커밋 메시지는 한글을 포함해야 합니다.")


# 커밋 대상 파일 검증
def validate_files(files):
    changed = git(
        "diff", "HEAD", "--name-only", "--no-renames", "-z"
    ).split("\0")

    untracked = git(
        "ls-files", "--others", "--exclude-standard", "-z"
    ).split("\0")

    available = set(changed + untracked)

    for file in files:
        if file not in available:
            raise ValueError(f"변경 대상이 아닌 파일: {file}")

        name = Path(file).name.lower()

        if (
            name == ".env"
            or name.startswith(".env.")
            or name.endswith((".pem", ".key", ".p12", ".jks"))
        ):
            raise ValueError(f"민감 정보 포함 가능 파일: {file}")


# 지정된 파일만 staging
def stage(files):
    git("--literal-pathspecs", "add", "--", *files)


# staged 변경사항 검증
def validate_staged(files):
    staged = git(
        "diff", "--cached", "--name-only", "--no-renames", "-z"
    ).split("\0")

    if set(staged) != set(files):
        raise ValueError("staged 파일과 요청 파일이 일치하지 않습니다.")

    git("diff", "--cached", "--check")

    diff = git("diff", "--cached")

    secret_pattern = (
        r"(?i)(password|secret|api[_-]?key|access[_-]?token)"
        r"\s*[:=]\s*[\"'][^\"']+[\"']"
    )

    for line in diff.splitlines():
        if line.startswith("+") and re.search(secret_pattern, line):
            raise ValueError("민감 정보 포함 가능성이 발견되었습니다.")

    print("[Staged Diff]")
    print(diff)


# 커밋 및 결과 확인
def commit(message, files):
    git("commit", "-m", message)

    print("[Commit ID]")
    print(git("rev-parse", "HEAD"))

    print("[Commit Message]")
    print(git("log", "-1", "--format=%s"))

    committed = git(
        "diff-tree", "--no-commit-id",
        "--name-only", "--no-renames", "-r", "-z", "HEAD"
    ).split("\0")

    print("[Committed Files]")
    print("\n".join(committed))

    print("[Remaining Changes]")
    print(git("status", "--short"))

    if set(committed) != set(files):
        raise ValueError("실제 커밋 파일과 요청 파일이 일치하지 않습니다.")


# 실행
def main():
    if len(sys.argv) < 3:
        print("사용법: python git-commit.py <메시지> <파일...>")
        return 1

    message = sys.argv[1]
    files = sys.argv[2:]

    try:
        check_repository()
        validate_message(message)
        validate_files(files)

        stage(files)
        validate_staged(files)

        commit(message, files)

        print("[PASS] 커밋 완료")
        return 0

    except (RuntimeError, ValueError, OSError) as error:
        print(f"[FAIL] {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())