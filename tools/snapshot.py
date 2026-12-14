#!/usr/bin/env python3
"""
학교 사이트 스냅샷 도구 (CTF 실습 환경 제작용)

nwas.woosuk.ac.kr 의 공개 정적 리소스를 경로 구조 그대로 temp/site/ 에 내려받고,
CSS 안의 url() 참조를 따라가며 재귀적으로 확장한다.

수집만 한다. 재구성(Flask/Jinja2)은 별도.

사용법:
    python3 tools/snapshot.py                # seeds.txt 기준 전체 수집
    python3 tools/snapshot.py --only-new     # 이미 받은 건 건너뜀
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.parse import urljoin, urlparse, urlunparse

import urllib.request
import urllib.error

BASE = "https://nwas.woosuk.ac.kr"
ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "temp" / "site"
RAW = ROOT / "temp" / "raw"
MANIFEST = ROOT / "temp" / "manifest.json"
SEEDS = ROOT / "temp" / "seeds.txt"

# 사이트 WAF가 curl/python 기본 UA를 차단한다. 브라우저와 동일한 헤더가 필요.
HEADERS = {
    "User-Agent": (
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
        "(KHTML, like Gecko) Chrome/139.0.0.0 Safari/537.36"
    ),
    "Accept": "*/*",
    "Accept-Language": "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7",
    "Referer": f"{BASE}/main/index.do",
}

CSS_URL_RE = re.compile(r"""url\(\s*['"]?([^)'"]+?)['"]?\s*\)""")
# xadl/xfdl/xjs 안에서 참조하는 리소스 경로
NEX_PATH_RE = re.compile(r"""["'](/(?:ui|common|nexacro|netfunnel)/[^"'?\s]+\.(?:js|css|png|gif|jpg|jpeg|svg|xml|json))["']""")


def strip_query(url: str) -> str:
    p = urlparse(url)
    return urlunparse((p.scheme, p.netloc, p.path, "", "", ""))


def local_path(url: str) -> Path:
    path = urlparse(url).path.lstrip("/")
    if not path or path.endswith("/"):
        path += "index.html"
    return OUT / path


def fetch(url: str, retries: int = 3) -> tuple[int, bytes | None, str]:
    """(status, body, content_type). 실패 시 body=None."""
    req = urllib.request.Request(url, headers=HEADERS)
    for attempt in range(retries):
        try:
            with urllib.request.urlopen(req, timeout=45) as r:
                return r.status, r.read(), r.headers.get("Content-Type", "")
        except urllib.error.HTTPError as e:
            return e.code, None, ""
        except Exception:
            if attempt == retries - 1:
                return 0, None, ""
            time.sleep(1.5 * (attempt + 1))
    return 0, None, ""


def discover(url: str, body: bytes, ctype: str) -> set[str]:
    """받은 파일에서 추가 리소스 URL을 뽑아낸다."""
    found: set[str] = set()
    is_css = "css" in ctype or url.endswith(".css")
    is_codeish = url.endswith((".js", ".xml", ".json"))
    if not (is_css or is_codeish):
        return found
    try:
        text = body.decode("utf-8", errors="replace")
    except Exception:
        return found

    if is_css:
        for m in CSS_URL_RE.finditer(text):
            ref = m.group(1).strip()
            if ref.startswith(("data:", "#", "about:")):
                continue
            ref = ref.split("#")[0]
            found.add(strip_query(urljoin(url, ref)))

    if is_codeish:
        for m in NEX_PATH_RE.finditer(text):
            found.add(BASE + m.group(1))

    return {u for u in found if u.startswith(BASE)}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--only-new", action="store_true", help="이미 받은 파일 건너뜀")
    ap.add_argument("--workers", type=int, default=6, help="동시 다운로드 수 (서버 배려해 낮게)")
    ap.add_argument("--max-rounds", type=int, default=6, help="재귀 확장 최대 라운드")
    ap.add_argument("--seeds", type=Path, default=SEEDS, help="seed URL 목록 파일")
    args = ap.parse_args()

    seeds_file: Path = args.seeds
    if not seeds_file.exists():
        print(f"seed 파일이 없습니다: {seeds_file}", file=sys.stderr)
        return 1

    OUT.mkdir(parents=True, exist_ok=True)
    RAW.mkdir(parents=True, exist_ok=True)

    queue = {
        strip_query(line.strip())
        for line in seeds_file.read_text(encoding="utf-8").splitlines()
        if line.strip() and not line.startswith("#")
    }
    seen: set[str] = set()
    manifest: dict[str, dict] = {}
    if MANIFEST.exists():
        manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))

    for rnd in range(1, args.max_rounds + 1):
        todo = sorted(queue - seen)
        if not todo:
            break
        print(f"\n=== round {rnd}: {len(todo)}개 ===", flush=True)
        seen |= set(todo)
        new_urls: set[str] = set()

        def work(url: str):
            dest = local_path(url)
            if args.only_new and dest.exists() and dest.stat().st_size > 0:
                body = dest.read_bytes()
                return url, 200, body, "", True
            status, body, ctype = fetch(url)
            return url, status, body, ctype, False

        with ThreadPoolExecutor(max_workers=args.workers) as ex:
            for url, status, body, ctype, cached in ex.map(work, todo):
                rel = urlparse(url).path
                if status == 200 and body is not None:
                    dest = local_path(url)
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    if not cached:
                        dest.write_bytes(body)
                    manifest[rel] = {
                        "url": url,
                        "status": status,
                        "bytes": len(body),
                        "content_type": ctype,
                        "local": str(dest.relative_to(ROOT)),
                    }
                    new_urls |= discover(url, body, ctype)
                    tag = "cache" if cached else "  ok "
                    print(f"{tag} {len(body):>9,}  {rel}", flush=True)
                else:
                    manifest[rel] = {"url": url, "status": status, "bytes": 0}
                    print(f"  {status:<3}          {rel}", flush=True)

        queue |= new_urls

    MANIFEST.write_text(json.dumps(manifest, indent=1, ensure_ascii=False), encoding="utf-8")
    ok = sum(1 for v in manifest.values() if v.get("status") == 200)
    total_bytes = sum(v.get("bytes", 0) for v in manifest.values())
    print(f"\n완료: {ok}/{len(manifest)} 성공, {total_bytes:,} bytes")
    print(f"manifest: {MANIFEST.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
