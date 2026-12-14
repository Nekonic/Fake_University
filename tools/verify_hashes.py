#!/usr/bin/env python3
"""
스냅샷 무결성 검증기.

두 가지를 따로 확인한다.

  --against-origin   수집 충실도: temp/site 파일 == 원본 사이트가 지금 주는 파일
                     (원본을 다시 받아 SHA-256 을 비교한다. 접근 권한 필요)

  --against-server   서빙 무결성: temp/site 파일 == 우리 복제본이 내보내는 바이트
                     (로컬에 띄운 컨테이너로 요청해 비교한다)

사용법:
    python3 tools/verify_hashes.py --against-server --base http://localhost:8080
    python3 tools/verify_hashes.py --against-origin
    python3 tools/verify_hashes.py --against-server --ext .js .css   # 확장자 한정
"""
from __future__ import annotations

import argparse
import hashlib
import sys
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SITE = ROOT / "temp" / "site"
ORIGIN = "https://nwas.woosuk.ac.kr"

# 원본 WAF 가 기본 User-Agent 를 차단하므로 브라우저와 동일한 헤더가 필요하다.
HEADERS = {
    "User-Agent": (
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
        "(KHTML, like Gecko) Chrome/139.0.0.0 Safari/537.36"
    ),
    "Accept": "*/*",
    "Accept-Language": "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7",
    "Referer": f"{ORIGIN}/main/index.do",
}

GREEN, RED, YELLOW, DIM, RESET = "\033[32m", "\033[31m", "\033[33m", "\033[2m", "\033[0m"


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def local_files(exts: list[str] | None) -> list[Path]:
    files = [p for p in SITE.rglob("*") if p.is_file()]
    if exts:
        files = [p for p in files if p.suffix.lower() in exts]
    return sorted(files)


def url_path(p: Path) -> str:
    return "/" + p.relative_to(SITE).as_posix()


def fetch(url: str, timeout: int = 45) -> tuple[int, bytes | None]:
    req = urllib.request.Request(url, headers=HEADERS)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read()
    except urllib.error.HTTPError as e:
        return e.code, None
    except Exception:
        return 0, None


def main() -> int:
    ap = argparse.ArgumentParser()
    mode = ap.add_mutually_exclusive_group(required=True)
    mode.add_argument("--against-origin", action="store_true",
                      help="원본 사이트와 비교 (수집 충실도)")
    mode.add_argument("--against-server", action="store_true",
                      help="로컬 복제본과 비교 (서빙 무결성)")
    ap.add_argument("--base", default="http://localhost:8080",
                    help="--against-server 대상 베이스 URL")
    ap.add_argument("--ext", nargs="*", default=None,
                    help="검사할 확장자 (예: .js .css). 생략하면 전부")
    ap.add_argument("--workers", type=int, default=6)
    ap.add_argument("-v", "--verbose", action="store_true", help="일치 항목도 출력")
    args = ap.parse_args()

    if not SITE.exists():
        print(f"수집 디렉터리가 없다: {SITE}", file=sys.stderr)
        return 2

    exts = [e.lower() if e.startswith(".") else "." + e.lower() for e in args.ext] if args.ext else None
    files = local_files(exts)
    if not files:
        print("검사 대상 파일이 없다.", file=sys.stderr)
        return 2

    base = ORIGIN if args.against_origin else args.base.rstrip("/")
    label = "원본 사이트" if args.against_origin else base
    print(f"대상: {len(files)}개 파일  vs  {label}")
    print(f"{DIM}{'상태':6} {'로컬 SHA-256':18} {'원격 SHA-256':18} 경로{RESET}")
    print("-" * 100)

    match: list[Path] = []
    differ: list[tuple[Path, str, str]] = []
    missing: list[tuple[Path, int]] = []

    def check(p: Path):
        local = p.read_bytes()
        status, remote = fetch(base + url_path(p))
        return p, local, status, remote

    with ThreadPoolExecutor(max_workers=args.workers) as ex:
        for p, local, status, remote in ex.map(check, files):
            rel = url_path(p)
            lh = sha256(local)
            if status != 200 or remote is None:
                missing.append((p, status))
                print(f"{RED}{'MISS':6}{RESET} {lh[:16]}.. {'—':18} {rel}  {RED}HTTP {status}{RESET}")
                continue
            rh = sha256(remote)
            if lh == rh:
                match.append(p)
                if args.verbose:
                    print(f"{GREEN}{'OK':6}{RESET} {lh[:16]}.. {rh[:16]}.. {rel}")
            else:
                differ.append((p, lh, rh))
                print(f"{YELLOW}{'DIFF':6}{RESET} {lh[:16]}.. {rh[:16]}.. {rel}"
                      f"  {DIM}({len(local):,}B vs {len(remote):,}B){RESET}")

    print("-" * 100)
    total = len(files)
    print(f"일치 {GREEN}{len(match)}{RESET} / 불일치 {YELLOW}{len(differ)}{RESET} / "
          f"응답없음 {RED}{len(missing)}{RESET}  (전체 {total})")

    if missing:
        print(f"\n{DIM}응답없음 목록 (원본에 원래 없는 파일일 수 있다){RESET}")
        for p, st in missing:
            print(f"  HTTP {st:<4} {url_path(p)}")

    return 0 if not differ and not missing else 1


if __name__ == "__main__":
    raise SystemExit(main())
