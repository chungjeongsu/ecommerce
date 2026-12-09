#!/usr/bin/env bash

find_latest_plan() {
    local output_dir="$1"

    find "$output_dir" -mindepth 2 -maxdepth 2 -type f \
        -name '????-??-??_??-??-??-separate-plans.md' -printf '%T@ %p\n' |
        sort -nr |
        head -n 1 |
        cut -d ' ' -f 2-
}

list_task_ids() {
    local plan_file="$1"

    awk '
        /^## TASK-[0-9][0-9][0-9]\. / {
            id = $2
            sub(/\.$/, "", id)

            if (seen[id]++) invalid = 1
            else ids[++count] = id
        }
        END {
            if (invalid || count == 0) exit 1

            for (i = 1; i <= count; i++)
                print ids[i]
        }
    ' < "$plan_file"
}

get_task_content() {
    local plan_file="$1"
    local task_id="$2"

    list_task_ids "$plan_file" > /dev/null || return 1

    awk -v target="$task_id" '
        /^## TASK-[0-9][0-9][0-9]\. / {
            current = $2
            sub(/\.$/, "", current)

            if (current == target) found = 1
        }

        current == target { print }

        END {
            if (!found) exit 1
        }
    ' < "$plan_file"
}

get_task_hash() (
    set -o pipefail

    get_task_content "$1" "$2" | sha256sum | cut -d " " -f 1
)
