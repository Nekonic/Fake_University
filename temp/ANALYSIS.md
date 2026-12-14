# nwas.woosuk.ac.kr 정찰 결과

수집일: 2026-08-25 · 대상: `https://nwas.woosuk.ac.kr` (우석대학교 통합정보시스템)
용도: 내부망 CTF 실습 환경 베이스. **개인정보는 수집하지 않음** (아래 "개인정보 취급" 참조).

---

## 1. 스택

| 계층 | 실제 사용 기술 |
|---|---|
| 서버 | Tomcat + Spring MVC (`Request method 'POST' not supported` 오류 시그니처) |
| WAF | 국내 WAF 어플라이언스. 기본 curl/python UA 차단, `Signature ID: 111500017` |
| RIA | **Nexacro N** (`/ui/nexacrolib/`, 런타임 JS 약 6.5MB) |
| 테마 | **appTeal** (`/ui/_resource_/_theme_/appTeal/`, `theme_chrome.css` 825KB) |
| 로그인 페이지 | jQuery **1.8.2** + 클라이언트측 **RSA** (`rsa.js`/`jsbn.js`/`prng4.js`/`rng.js`) |
| Nexacro 셸 | jQuery **1.10.2** (jquery-ui 포함) |
| 대기열 | **NetFunnel** (`/netfunnel/netfunnel.js`) |
| 폰트 | NanumSquare(L/R/B/EB), NotoSansKR(Light/Regular/Medium/Bold) |

---

## 2. 인증 흐름

```
GET  /main/index.do          비로그인 → 로그인 HTML / 로그인됨 → Nexacro 셸
GET  /getRsa.do              → {"rsaExponent":"10001","rsaModulus":"<256 hex>","errorCode":"0"}
                                ※ 1024비트 RSA, e=65537
     클라이언트: new RSAKey(); setPublic(mod,exp); rsa.encrypt(pwd)
POST /doLogin.do             {loginId, loginPwd(RSA hex), confirmFlag, language}
                             errorCode "0"=성공 / "1"=암호화오류(reload) / "-1"=중복로그인 confirm
                             → confirmFlag="Y" 로 재시도하면 기존 세션 밀어내기
POST /main/index.do          mainFrm submit (userDivRcd, returnUrl)
```

**CTF 소재로 눈여겨볼 지점**
- `returnUrl` 이 `$("#mainFrm").attr("action", returnUrl)` 로 검증 없이 들어감 → 오픈 리다이렉트/폼 액션 하이재킹
- `confirmFlag=Y` 로 타 세션 강제 종료 가능
- `userDivRcd` 가 클라이언트 hidden 필드 (권한 구분자, `CC00501`=학생)
- RSA 1024비트, 패딩 방식 확인 필요 (jsbn 기본 PKCS#1 v1.5)
- `/getRsa.do` 는 **비인증 공개**

---

## 3. 부트스트랩 (로그인 후 index.do 인라인 스크립트)

```js
initialData["gv_hasUserSession"] = "true";
initialData["gv_userDivRcd"]     = "CC00501";   // 학생
initialData["gv_operEnv"]        = "production";
initialData["gv_siteTitle"]      = "우석대학교 - 통합정보시스템";
initialData["gv_language"]       = "ko";
initialData["gv_appUrl"]         = "https://nwas.woosuk.ac.kr";
initialData["gv_checkSugangNetfunnel"] = "false";
fn_initNexacro({ operEnv:"production", uiPath:"/ui", screeninfo, initialData });
```

screeninfo 4종:

| id | type | xadl |
|---|---|---|
| screen_generated_basemdi | desktop | `AppMainFrame.xadl.js` |
| screen_generated_MobMainFrame | mobile_small | `MobMainFrame.xadl.js` |
| screen_generated_MobMainFrame2 | mobile_medium | `MobMainFrame.xadl.js` |
| screen_generated_MobMainFrame3 | mobile_large | `MobMainFrame.xadl.js` |

`fn_initNexacro` 는 `/common/js/nexacro.js` (40KB, **난독화됨** — hex 문자열 배열 방식)에 정의.
그 안에 다중창 감지 문자열 `중복창이 감지되었습니다` 와 `path=/main/index.do` 쿠키 조작이 있음.

---

## 4. 다중 창 차단

새 탭으로 `/main/index.do` 를 열면 기존/신규 탭이 `/main/notAllowMultiWindow.do` 로 튕김.
클라이언트측 로직이 `nexacro.js` 안에 난독화되어 있고 쿠키(`path=/main/index.do`)로 상태를 공유.
→ 클라이언트 전용 방어이므로 **우회 가능성이 CTF 문제로 성립**.

---

## 5. 전송 포맷

**단순 JSON**
```
GET /main/getSessionTimer.do
→ application/json
  {"lastAccessedTime":1787597384269,"maxInactiveInterval":7200}
```

**Nexacro Dataset XML** (데이터 엔드포인트 전부)
```xml
<?xml version="1.0" encoding="UTF-8"?>
<Root xmlns="http://www.nexacroplatform.com/platform/dataset">
  <Parameters>
    <Parameter id="ErrorCode" type="int">0</Parameter>
    <Parameter id="ErrorMsg" type="string">…</Parameter>
  </Parameters>
  <Dataset id="ds_list">
    <ColumnInfo><Column id="col1" type="STRING" size="256"/></ColumnInfo>
    <Rows><Row><Col id="col1">값</Col></Row></Rows>
  </Dataset>
</Root>
```
요청도 동일 XML 로 입력 데이터셋(`ds_cond` 등)을 실어 보냄.
누락 시 `ErrorCode=-1`, `ErrorMsg="Required DataSet parameter 'ds_cond' is not present"`.

---

## 6. 서버 엔드포인트

| 엔드포인트 | 크기 | 내용 |
|---|---|---|
| `/main/index.do` | 4.5KB / 297KB | 로그인 화면 / Nexacro 셸 |
| `/main/notAllowMultiWindow.do` | — | 다중창 차단 페이지 |
| `/getRsa.do` | 소 | RSA 공개키 (비인증) |
| `/doLogin.do` | 소 | 로그인 |
| `/main/sessionLogin.do` | 7.2KB | 세션 초기화 |
| `/main/getSessionTimer.do` | 361B | 세션 킵얼라이브 (주기 폴링) |
| `/main/selectMain.do` | **10.7MB** | 전역 데이터셋 일괄 로드 |
| `/portlet/selectHaksaNoticeList.do` | 5.9KB | 학사공지 |
| `/portlet/selectSuupList.do` | 2.9KB | 수업 목록 |
| `/portlet/selectHaksaSchedule.do` | 1.8KB | 학사일정 |

---

## 7. 전역 데이터셋 (`selectMain.do` 가 채움)

| 이름 | 행 | 열 | 성격 |
|---|---|---|---|
| `gds_menu` | 132 | 22 | 메뉴 트리 — **전량 수집** (`temp/datasets/gds_menu.psv`) |
| `gds_cmmnCode` | 16,313 | 43 | 공통코드 마스터 (10.7MB의 정체) |
| `gds_multiLang` | 2,929 | 18 | 다국어 라벨 |
| `gds_popup` | 1,881 | 4 | 화면/팝업 레지스트리 |
| `gds_message` | 1,304 | 4 | 메시지 카탈로그 |
| `gds_year` | 806 | 30 | 학년도/학기 |
| `gds_openMenu` | 0 | 4 | 열린 탭 상태 |
| `gds_myMenu` | 0 | 2 | 즐겨찾기 |
| `gds_userInfo` | 1 | 84 | ⚠️ **개인정보 — 컬럼명만** |
| `gds_dept` | 1 | 72 | ⚠️ **소속 식별 — 컬럼명만** |

전체 컬럼 정의: `temp/datasets/_schema.json`

### 메뉴 트리 구조
최상위 2개: `5713 학생서비스`(데스크톱), `6361 모바일메뉴`.
`menuUrl` 형식 `hak/ccr::extCcrCTlsnReqForStud.xfdl` → `/ui/hak/ccr/extCcrCTlsnReqForStud.xfdl.js`
고유 화면 65개. 모듈: `hak/{ccr,csr,crs,cte,css,cgt,cgd,ccs,suo}`, `ppe/{adr,akc,phy}`, `srv/{vot,ssp}`, `Portlet`.

---

## 8. 개인정보 취급

`gds_userInfo` 에 `ssn`(주민번호), `pid`, `certdn`(인증서 DN), `mbtlnum`, `adres1/2`,
`email`, `sessionId`, `connectIp` 등이 존재.
**이 데이터셋과 `gds_dept` 는 컬럼명만 기록했고 값은 브라우저 밖으로 꺼내지 않았음.**
재구성 시 전부 합성 데이터로 채운다.

수집된 `.xfdl.js` / 테마 / 런타임은 애플리케이션 코드이며 개인 데이터를 포함하지 않음.

---

## 9. 원본 사이트의 깨진 참조 (재현 여부는 선택)

CSS가 참조하지만 서버에 없는 파일 (404):
- `/common/font/NotoSansKR-{Bold,Light,Medium,Regular}.ttf`
- `/common/font/fontst/NotoSansKR-Regular.eot`

메뉴가 가리키지만 없는 화면 (404) — 모바일 메뉴 "기타" 하위 5개:
- `/ui/Portlet/PORTLET_M0{1,2,3,4,5}.xfdl.js`

실제 존재하는 포틀릿: `MainPortlet_M10.xfdl.js`, `PortletFragment_M0{3,5,6,8}.xfdl.js`

---

## 10. 수집 현황

248/258 성공, 17.8MB. 실패 10건은 전부 위 9번의 원본 404.
경로 구조 그대로 `temp/site/` 에 보존. 매니페스트: `temp/manifest.json`.
