# .agents/skills/implementation/sandbox_probe.py
import os
import stat
import subprocess

socket_dir = f"/tmp/codex-daemon-{os.geteuid()}"
mode = stat.S_IMODE(os.stat(socket_dir).st_mode)
print(f"socket_mode={mode:04o}", flush=True)

if mode != 0o700:
    raise SystemExit("Main Agent 명령이 샌드박스 밖에서 실행되지 않았습니다.")

result = subprocess.run(
    ["codex", "sandbox", "--permission-profile", ":read-only", "--", "/bin/true"],
    check=False,
)
raise SystemExit(result.returncode)