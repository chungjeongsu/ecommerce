import json
import re
import sys
from pathlib import Path


def load_expected(path):
    with open(path, encoding="utf-8") as file:
        data = json.load(file)

    if not isinstance(data, dict) or not data:
        raise ValueError("도메인 규칙 JSON은 비어 있지 않은 객체여야 합니다.")

    expected = set()

    for domain, responsibilities in data.items():
        if not isinstance(responsibilities, dict) or not responsibilities:
            raise ValueError(f"잘못된 도메인 구조: {domain}")

        for responsibility, invariants in responsibilities.items():
            if not isinstance(invariants, dict) or not invariants:
                raise ValueError(f"잘못된 책임 구조: {responsibility}")

            for invariant_id, description in invariants.items():
                if not isinstance(invariant_id, str) or not isinstance(description, str):
                    raise ValueError(f"잘못된 규칙 항목: {invariant_id}")

                expected.add(f"[{invariant_id}] {description}")

    if not expected:
        raise ValueError("검증할 규칙 시나리오가 없습니다.")

    return expected


def extract_actual(path):
    if not path.exists():
        raise FileNotFoundError(f"테스트 경로가 없습니다: {path}")

    pattern = r'@DisplayName\s*\(\s*"([^"]*)"\s*\)'
    actual = set()
    files = [path] if path.is_file() else list(path.rglob("*.java"))

    if not files:
        raise ValueError(f"Java 테스트 파일이 없습니다: {path}")

    for file in files:
        content = file.read_text(encoding="utf-8")
        actual.update(re.findall(pattern, content))

    return actual


def verify(expected, actual):
    missing = expected - actual

    for name in sorted(expected):
        status = "FAIL" if name in missing else "PASS"
        print(f"[{status}] {name}")

    return 1 if missing else 0


def main():
    if len(sys.argv) != 3:
        print("사용법: python verify-test-spec.py <domain-requirement-analyze.json> <테스트 파일 또는 디렉터리>", file=sys.stderr)
        return 1

    try:
        expected = load_expected(Path(sys.argv[1]))
        actual = extract_actual(Path(sys.argv[2]))
        return verify(expected, actual)
    except (OSError, ValueError, json.JSONDecodeError) as error:
        print(f"[FAIL] {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
