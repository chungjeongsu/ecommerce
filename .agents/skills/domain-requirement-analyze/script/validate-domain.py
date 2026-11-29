import json
import re
import sys


# JSON 로딩
def load_json(path):
    with open(path, encoding="utf-8") as file:
        return json.load(file, object_pairs_hook=check_duplicate_keys)


# JSON Key 중복 검증
def check_duplicate_keys(pairs):
    result = {}

    for key, value in pairs:
        if key in result:
            raise ValueError(f"중복 Key: {key}")

        result[key] = value

    return result


# 객체 검증
def validate_object(value, name):
    if not isinstance(value, dict) or not value:
        raise ValueError(f"잘못된 객체: {name}")


# 문자열 검증
def validate_text(value, name):
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"잘못된 문자열: {name}")


# 불변식 ID 검증
def validate_id(invariant_id, invariant_ids):
    if not re.fullmatch(r"[A-Z]+-[0-9]{3}", invariant_id):
        raise ValueError(f"잘못된 ID 형식: {invariant_id}")

    if invariant_id in invariant_ids:
        raise ValueError(f"중복 불변식 ID: {invariant_id}")


# 도메인 구조 검증
def validate_domain(data):
    invariant_ids = set()

    validate_object(data, "root")

    for domain, responsibilities in data.items():
        validate_text(domain, "도메인명")
        validate_object(responsibilities, domain)

        for responsibility, invariants in responsibilities.items():
            validate_text(responsibility, "책임명")
            validate_object(invariants, responsibility)

            for invariant_id, description in invariants.items():
                validate_id(invariant_id, invariant_ids)
                validate_text(description, invariant_id)

                invariant_ids.add(invariant_id)

    return len(invariant_ids)


# 실행
def main():
    if len(sys.argv) != 2:
        print("사용법: python validate-domain.py <파일 경로>")
        return 1

    try:
        data = load_json(sys.argv[1])
        count = validate_domain(data)

        print(f"[PASS] 불변식 {count}개 검증 완료")
        return 0

    except (OSError, ValueError) as error:
        print(f"[FAIL] {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())