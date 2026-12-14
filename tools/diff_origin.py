#!/usr/bin/env python3
"""
원본 사이트와 복제본의 HTTP 응답을 항목별로 대조한다.

정적 파일 바이트 비교는 verify_hashes.py 가 한다. 이 도구는 그쪽이 못 보는 것을 본다:
상태코드, 리다이렉트 Location, 응답 헤더, 쿠키 속성, 동적 본문.

비인증 표면만 다룬다. 인증이 필요한 엔드포인트는 원본이 실제 개인 데이터를 돌려주므로
바이트 대조 대상이 아니다(구조 대조는 별도).

휘발성 값은 정규화한다:
  Date / Set-Cookie 의 값·Expires / _RESOURCE_VERSION_ / rsaModulus /
  lastAccessedTime / Content-Length(본문이 다를 때)

사용법:
    python3 tools/diff_origin.py --clone http://localhost:8080
    python3 tools/diff_origin.py --clone http://localhost:8080 --only headers
    python3 tools/diff_origin.py --clone http://localhost:8080 -v
"""
from __future__ import annotations

import argparse
import difflib
import re
import sys
import urllib.error
import urllib.request

ORIGIN = "https://nwas.woosuk.ac.kr"

UA = ("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/139.0.0.0 Safari/537.36")
BASE_HEADERS = {
    "User-Agent": UA,
    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
    "Accept-Language": "ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7",
}

G, R, Y, D, X = "\033[32m", "\033[31m", "\033[33m", "\033[2m", "\033[0m"

# 서버마다 반드시 달라지는 헤더 — 비교에서 제외한다.
VOLATILE_HEADERS = {"date", "content-length", "connection", "keep-alive",
                    "transfer-encoding", "set-cookie"}

# 본문 안의 휘발성 값 → 고정 토큰
BODY_NORMALIZERS = [
    (re.compile(rb'(_RESOURCE_VERSION_\s*=\s*")\d+(")'), rb'\1<TS>\2'),
    (re.compile(rb'("rsaModulus"\s*:\s*")[0-9a-f]+(")'), rb'\1<MOD>\2'),
    (re.compile(rb'("lastAccessedTime"\s*:\s*)\d+'), rb'\1<TS>'),
    (re.compile(rb'(\?ver=)\d+'), rb'\1<TS>'),
]


class Case:
    def __init__(self, name, path, method="GET", body=None, headers=None,
                 compare_body=True, note=""):
        self.name, self.path, self.method = name, path, method
        self.body = body.encode() if isinstance(body, str) else body
        self.headers = headers or {}
        self.compare_body = compare_body
        self.note = note


CASES = [
    Case("로그인 리다이렉트", "/main/index.do", compare_body=True),
    Case("로그인 페이지", "/login.do?userDivRcd="),
    Case("RSA 공개키", "/getRsa.do", headers={"X-Requested-With": "XMLHttpRequest"}),
    Case("세션 타이머(GET)", "/main/getSessionTimer.do"),
    Case("세션 타이머(POST=405)", "/main/getSessionTimer.do", method="POST", body=""),
    Case("404 페이지", "/__no_such_path__.do"),
    Case("404 정적", "/common/css/__no_such__.css"),
    Case("favicon", "/favicon.ico"),
    Case("다중창 차단", "/main/notAllowMultiWindow.do"),
    Case("정적 CSS", "/common/css/login.css"),
    Case("정적 JS", "/common/js/login.js"),
    Case("Nexacro 런타임", "/ui/nexacrolib/framework/Framework.js"),
    Case("테마 CSS", "/ui/_resource_/_theme_/appTeal/theme_chrome.css"),
    Case("ADL", "/ui/AppMainFrame.xadl.js"),
    Case("ver 쿼리 무시", "/ui/AppMainFrame.xadl.js?ver=1787596490109"),
    Case("Nexacro 라이선스", "/nexacro/NexacroN_client_license.xml"),
    Case("경로탈출(..)", "/common/../../../../etc/passwd"),
    Case("경로탈출(%2e)", "/ui/%2e%2e%2f%2e%2e%2fetc/passwd"),
    Case("포틀릿 비인증", "/portlet/selectHaksaSchedule.do", method="POST", body="",
         headers={"Content-Type": "text/xml"}),
    Case("doAction 비인증", "/nx/doAction.do", method="POST", body="",
         headers={"Content-Type": "text/xml"}),
    Case("CORS preflight", "/getRsa.do", method="OPTIONS",
         headers={"Origin": "https://example.test",
                  "Access-Control-Request-Method": "GET"}),
    Case("Origin 부착 GET", "/getRsa.do", headers={"Origin": "https://example.test"}),
]


def fetch(base: str, c: Case):
    url = base + c.path
    h = dict(BASE_HEADERS)
    h.update(c.headers)
    req = urllib.request.Request(url, data=c.body, headers=h, method=c.method)
    op = urllib.request.build_opener(NoRedirect)
    try:
        r = op.open(req, timeout=45)
        return r.status, dict(r.headers), r.read()
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read()
    except Exception as e:
        return 0, {"_error": str(e)}, b""


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):
        return None


def norm_headers(h: dict) -> dict:
    out = {}
    for k, v in h.items():
        lk = k.lower()
        if lk in VOLATILE_HEADERS:
            continue
        out[lk] = v
    return out


def norm_cookies(h: dict) -> list[str]:
    """Set-Cookie 는 값을 빼고 이름·속성만 비교한다."""
    raw = [v for k, v in h.items() if k.lower() == "set-cookie"]
    out = []
    for c in raw:
        parts = [p.strip() for p in c.split(";")]
        name = parts[0].split("=", 1)[0]
        attrs = sorted(p.split("=", 1)[0] for p in parts[1:] if p)
        out.append(f"{name}; {'; '.join(attrs)}")
    return sorted(out)


def norm_body(b: bytes) -> bytes:
    for pat, rep in BODY_NORMALIZERS:
        b = pat.sub(rep, b)
    return b


def show_body_diff(a: bytes, b: bytes, limit: int = 14):
    try:
        al = a.decode("utf-8", "replace").splitlines()
        bl = b.decode("utf-8", "replace").splitlines()
    except Exception:
        print(f"      (바이너리: {len(a)}B vs {len(b)}B)")
        return
    d = [l for l in difflib.unified_diff(al, bl, "원본", "복제본", lineterm="", n=0)]
    for line in d[:limit]:
        col = R if line.startswith("-") else (G if line.startswith("+") else D)
        print(f"      {col}{line[:150]}{X}")
    if len(d) > limit:
        print(f"      {D}... 그 외 {len(d)-limit}줄{X}")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--clone", default="http://localhost:8080")
    ap.add_argument("--only", choices=["status", "headers", "cookies", "body"])
    ap.add_argument("-v", "--verbose", action="store_true")
    args = ap.parse_args()

    clone = args.clone.rstrip("/")
    print(f"원본: {ORIGIN}\n복제: {clone}\n")

    total_diff = 0
    for c in CASES:
        os_, oh, ob = fetch(ORIGIN, c)
        cs, ch, cb = fetch(clone, c)

        issues = []

        if os_ != cs:
            issues.append(("status", f"{os_} → {cs}"))

        onh, cnh = norm_headers(oh), norm_headers(ch)
        for k in sorted(set(onh) | set(cnh)):
            ov, cv = onh.get(k), cnh.get(k)
            if ov != cv:
                issues.append(("header", f"{k}: {ov!r} → {cv!r}"))

        oc, cc = norm_cookies(oh), norm_cookies(ch)
        if oc != cc:
            issues.append(("cookie", f"{oc} → {cc}"))

        body_differs = False
        if c.compare_body:
            nob, ncb = norm_body(ob), norm_body(cb)
            if nob != ncb:
                body_differs = True
                issues.append(("body", f"{len(ob)}B vs {len(cb)}B"))

        if args.only:
            issues = [i for i in issues if i[0] == args.only]

        if not issues:
            print(f"{G}✓{X} {c.name:22} {D}{c.method} {c.path[:48]}{X}")
            continue

        total_diff += 1
        print(f"{R}✗{X} {c.name:22} {D}{c.method} {c.path[:48]}{X}")
        for kind, msg in issues:
            print(f"    {Y}{kind:7}{X} {msg[:160]}")
        if body_differs and args.verbose:
            show_body_diff(norm_body(ob), norm_body(cb))

    print(f"\n{'-'*70}")
    if total_diff == 0:
        print(f"{G}차이 없음 — {len(CASES)}개 항목 전부 일치{X}")
    else:
        print(f"{R}{total_diff}/{len(CASES)} 항목에서 차이 발견{X}")
    return 0 if total_diff == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
