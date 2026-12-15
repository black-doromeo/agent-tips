#!/usr/bin/env python3
"""툭! 체크리스트 SYNC 전송 최소 예시.

사용법: sync-example.py items.json
items.json은 AGENT.md 3번 형식의 JSON 배열 파일.
폰에 am broadcast를 실행하는 방법은 환경마다 다르므로,
아래 run_on_phone()만 자기 연결 방식(adb, SSH 등)으로 바꾸면 된다.
기본값은 adb가 연결된 경우를 가정한다.
"""
import base64, json, subprocess, sys, pathlib

items = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
b64 = base64.b64encode(json.dumps(items, ensure_ascii=False).encode()).decode()
cmd = ("am broadcast -n com.muse.schedulenote/.SyncReceiver "
       f"-a com.muse.schedulenote.SYNC --es items_b64 '{b64}'")

def run_on_phone(command: str) -> int:
    # 예: adb shell. SSH 등으로 바꿔도 된다.
    return subprocess.run(["adb", "shell", command]).returncode

sys.exit(run_on_phone(cmd))
