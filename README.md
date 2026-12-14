# fake_University

우석대학교 통합정보시스템(`nwas.woosuk.ac.kr`)을 재현한 **내부망 CTF 실습 환경**.

원본 사이트의 공개 정적 리소스를 수집해서, 실제와 같은 스택 위에 서버측만 새로 구현했다.
UI 계층은 진짜 Nexacro N 런타임과 진짜 화면 정의(`.xfdl.js`)를 그대로 쓴다.

---

## 스택

| 계층 | 원본 | 이 프로젝트 |
|---|---|---|
| 웹서버 | TmaxSoft WebtoB | — |
| WAS | TmaxSoft JEUS | Tomcat 9 |
| 프레임워크 | Spring Framework 5.x / javax.servlet | Spring Boot 2.7.18 / Java 17 |
| 패키징 | — | WAR (`ROOT.war`) |
| 뷰 | JSP(추정) | JSP |
| 세션 | Spring Session, `SESSION` 쿠키 = base64(UUID) | 동일 |
| UI | Nexacro N + jQuery 1.10.2 | 수집한 원본 그대로 |
| 로그인 | jQuery 1.8.2 + 클라이언트 RSA | 원본 그대로 |

JEUS·WebtoB는 TmaxSoft 상용 제품이라 대체했다. 서블릿 API 레벨(javax, Servlet 4.0)이
같으므로 애플리케이션 계층의 동작은 동일하다.

---

## 실행

Docker만 있으면 된다. 호스트에 JDK나 Maven을 깔 필요 없다.

```bash
docker compose up --build
```

브라우저에서 <http://localhost:8080> 접속.

**테스트 계정**: `20240001` / `test1234`

개별 실행:

```bash
docker build -t nwas-clone .
docker run --rm -p 8080:8080 nwas-clone
```

테스트만:

```bash
docker run --rm -v "$PWD":/build -w /build maven:3.9-eclipse-temurin-17 mvn -B test
```

---

## 수집 리소스

`temp/site/` 에 원본 경로 구조 그대로 들어 있다 (302파일 19MB). 저장소에 포함되어 있으므로
클론 후 바로 빌드된다 — Dockerfile 이 이 디렉터리를 이미지의 `/app/static` 으로 복사한다.

| 분류 | 내용 |
|---|---|
| Nexacro N 런타임 | `/ui/nexacrolib/` 15개 모듈, 약 6.5MB |
| appTeal 테마 | `theme_chrome.css` 825KB + 이미지 108개 |
| 화면 정의 | `.xfdl.js` 115개 (`hak/`, `ppe/`, `srv/`, `Portlet/`, `CMM/`) |
| 프레임 | Main/Top/Left/MDI/Login + ADL 2종 |
| 공통 라이브러리 | `com*.xjs.js` 13개 |
| 로그인 스택 | jQuery 1.8.2 + RSA 4종 + `login.js` |
| 폰트 | NanumSquare 4종, Noto Sans KR 4종 |

수집한 파일은 원본과 SHA-256 이 전부 일치한다. 검증:

```bash
python3 tools/verify_hashes.py --against-origin
```

### 재수집

```bash
python3 tools/snapshot.py --only-new
python3 tools/snapshot.py --seeds temp/seeds_screens.txt --only-new
```

수집 도구는 [tools/snapshot.py](tools/snapshot.py). 시드 목록에서 시작해 CSS의 `url()`과
JS 안의 리소스 경로를 따라 재귀적으로 확장하며, 결과를 `temp/site/` 에 저장하고
`temp/manifest.json` 에 기록한다.

원본 사이트 접근 권한이 필요하다. 학교 WAF가 기본 User-Agent를 차단하므로 도구가
브라우저와 동일한 헤더를 보낸다. 동시 요청은 기본 6개로 제한된다.

정찰 결과 전문은 [temp/ANALYSIS.md](temp/ANALYSIS.md) 참조.

---

## 결함

실제 결함만 원본 그대로남겼고,
각 위치에 `// CTF: 원본 동작 그대로` 주석을 달았다.

| 결함 | 위치 |
|---|---|
| `returnUrl` 무검증 → 폼 액션 하이재킹 | `LoginController` |
| `confirmFlag=Y` 만으로 타 세션 강제 종료 | `LoginController` |
| `userDivRcd` 를 클라이언트 hidden 필드에서 신뢰 | `LoginController` |
| 다중창 차단이 클라이언트 전용 (난독화 JS + 쿠키) | `nexacro.js` (원본 그대로 서빙) |
| CORS 전면 개방 (`*` + credentials) | `WebMvcConfig` |
| `/getRsa.do` 비인증 공개, RSA 1024비트 | `LoginController` |

문제 설계는 이 베이스 위에서 별도로 하면 된다.

---

## 엔드포인트

| 엔드포인트 | 메서드 | 응답 |
|---|---|---|
| `/main/index.do` | GET | 비인증 → 302 `/login.do?userDivRcd=` · 인증 → Nexacro 셸 |
| `/main/index.do` | POST | 로그인 후 `mainFrm` submit 착지점 |
| `/login.do` | GET | 로그인 화면 |
| `/getRsa.do` | GET | `{"rsaExponent","rsaModulus","errorCode"}` |
| `/doLogin.do` | POST | `errorCode` `0` 성공 / `1` 복호화 실패 / `-1` 중복로그인 / `9` 인증 실패 |
| `/main/sessionLogin.do` | POST | Nexacro XML — `ds_login` (84컬럼) |
| `/main/getSessionTimer.do` | GET | `{"lastAccessedTime","maxInactiveInterval":7200}` (POST 는 405) |
| `/main/selectMain.do` | POST | Nexacro XML — 전역 데이터셋 10종 |
| `/portlet/selectHaksaNoticeList.do` | POST | 학사공지 |
| `/portlet/selectSuupList.do` | POST | 수업 목록 |
| `/portlet/selectHaksaSchedule.do` | POST | 학사일정 |
| `/main/notAllowMultiWindow.do` | GET | 다중창 차단 안내 |

데이터 응답은 Nexacro Dataset XML 프로토콜을 따른다:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<Root xmlns="http://www.nexacroplatform.com/platform/dataset">
  <Parameters>
    <Parameter id="ErrorCode" type="int">0</Parameter>
    <Parameter id="ErrorMsg" type="string"></Parameter>
  </Parameters>
  <Dataset id="ds_list">
    <ColumnInfo><Column id="col1" type="STRING" size="256"/></ColumnInfo>
    <Rows><Row><Col id="col1">값</Col></Row></Rows>
  </Dataset>
</Root>
```

`ds_cond` 가 없으면 원본과 동일하게 응답한다:
`ErrorCode=-1`, `ErrorMsg="Required&#32;DataSet&#32;parameter&#32;&apos;ds_cond&apos;&#32;is&#32;not&#32;present"`

---

## 구조

```
tools/snapshot.py                수집 도구
temp/site/                       수집된 원본 리소스
temp/ANALYSIS.md                 정찰 결과 전문
temp/datasets/                   데이터셋 스키마 + 메뉴 트리
src/main/java/kr/ac/woosuk/nwas/
    nexacro/                     Dataset XML 직렬화·파싱
    crypto/                      RSA (jsbn 호환)
    data/                        메뉴 · 합성 데이터
    controller/                  .do 엔드포인트
    config/                      정적 서빙 · CORS · 세션
src/main/webapp/WEB-INF/views/   JSP
```
