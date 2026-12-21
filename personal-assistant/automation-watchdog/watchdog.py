#!/usr/bin/env python3
"""자동화가 조용히 멈췄는지 알아채는 작은 도구.

자동화(예약 작업, 수집기, 백업 등)가 성공할 때마다 한 줄을 남겨두고,
나중에 "마지막 성공이 너무 오래됐는지"를 확인한다.
오래됐으면 종료 코드 1로 끝나므로, 예약 작업이나 알림 스크립트에
그대로 붙일 수 있다. 네트워크도, 계정도 필요 없다.

사용법:
  python3 watchdog.py stamp 아침-브리핑          # 성공했을 때 기록
  python3 watchdog.py check 아침-브리핑 --max-age-hours 26
  python3 watchdog.py list
기록 파일 기본값: ~/.automation-watchdog.json (--file 로 바꿀 수 있음)
"""

import argparse
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

DEFAULT_FILE = Path.home() / ".automation-watchdog.json"


def load(path: Path) -> dict:
    if not path.exists():
        return {}
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, OSError):
        return {}
    return data if isinstance(data, dict) else {}


def save(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")


def human_age(seconds: float) -> str:
    if seconds < 3600:
        return f"{int(seconds // 60)}분"
    if seconds < 86400:
        return f"{seconds / 3600:.1f}시간"
    return f"{seconds / 86400:.1f}일"


def cmd_stamp(args) -> int:
    data = load(args.file)
    now = datetime.now(timezone.utc)
    data[args.name] = now.isoformat()
    save(args.file, data)
    print(f"기록했어요: {args.name} 마지막 성공 {now.astimezone():%Y-%m-%d %H:%M}")
    return 0


def cmd_check(args) -> int:
    data = load(args.file)
    raw = data.get(args.name)
    if not raw:
        print(f"⚠️ {args.name}: 성공 기록이 없어요. 한 번도 안 돌았거나 기록이 지워졌어요.")
        return 1
    try:
        last = datetime.fromisoformat(raw)
    except ValueError:
        print(f"⚠️ {args.name}: 기록 형식을 읽을 수 없어요 ({raw}).")
        return 1
    if last.tzinfo is None:
        last = last.replace(tzinfo=timezone.utc)
    age_seconds = (datetime.now(timezone.utc) - last).total_seconds()
    limit_seconds = args.max_age_hours * 3600
    when = f"{last.astimezone():%Y-%m-%d %H:%M}"
    if age_seconds > limit_seconds:
        print(
            f"⚠️ {args.name}: 마지막 성공이 {human_age(age_seconds)} 전({when})이에요. "
            f"기준 {args.max_age_hours:g}시간을 넘겼으니 멈췄는지 확인하세요."
        )
        return 1
    print(f"✅ {args.name}: 마지막 성공 {human_age(age_seconds)} 전({when}), 정상 범위예요.")
    return 0


def cmd_list(args) -> int:
    data = load(args.file)
    if not data:
        print("기록이 없어요. 먼저 stamp 로 성공을 남겨보세요.")
        return 0
    now = datetime.now(timezone.utc)
    for name in sorted(data):
        try:
            last = datetime.fromisoformat(data[name])
            if last.tzinfo is None:
                last = last.replace(tzinfo=timezone.utc)
            age = human_age((now - last).total_seconds())
            print(f"- {name}: 마지막 성공 {age} 전 ({last.astimezone():%Y-%m-%d %H:%M})")
        except ValueError:
            print(f"- {name}: 기록 형식을 읽을 수 없어요")
    return 0


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description="자동화가 조용히 멈췄는지 확인하기")
    parser.add_argument("--file", type=Path, default=DEFAULT_FILE, help="기록 파일 경로")
    sub = parser.add_subparsers(dest="command", required=True)

    p_stamp = sub.add_parser("stamp", help="성공했을 때 기록 남기기")
    p_stamp.add_argument("name", help="자동화 이름 (예: 아침-브리핑)")
    p_stamp.set_defaults(func=cmd_stamp)

    p_check = sub.add_parser("check", help="마지막 성공이 너무 오래됐는지 확인")
    p_check.add_argument("name", help="자동화 이름")
    p_check.add_argument(
        "--max-age-hours", type=float, default=26,
        help="이 시간(시간 단위)보다 오래되면 경고. 하루 1회 작업이면 26 정도가 적당해요",
    )
    p_check.set_defaults(func=cmd_check)

    p_list = sub.add_parser("list", help="기록된 자동화 전부 보기")
    p_list.set_defaults(func=cmd_list)

    args = parser.parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
