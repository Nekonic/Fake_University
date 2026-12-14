package kr.ac.woosuk.nwas.controller;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;

import kr.ac.woosuk.nwas.config.NwasProperties;
import kr.ac.woosuk.nwas.data.FixtureRepository;
import kr.ac.woosuk.nwas.data.MenuRepository;
import kr.ac.woosuk.nwas.nexacro.NexacroDataset;
import kr.ac.woosuk.nwas.nexacro.NexacroResponse;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlReader;
import kr.ac.woosuk.nwas.nexacro.NexacroXmlWriter;

/**
 * {@code /main/**} — 부트스트랩 · 전역 데이터셋 · 세션 계열.
 *
 * <p>부팅 순서(Frame/Login.xfdl.js 실측):
 * <pre>
 *   shell.jsp (gv_hasUserSession="true")
 *     → POST /main/sessionLogin.do   outds ds_login=ds_login  → gds_userInfo.copyRow(0, ds_login, 0)
 *     → POST /main/selectMain.do     outds 8종                → Iject.setSeprateFrame()
 *     → 이후 모든 트랜잭션 끝에서 GET /main/getSessionTimer.do
 * </pre>
 *
 * <p>응답 XML 규약은 {@link NexacroXmlWriter} 가 지킨다(파서가 문자열 스캐너라
 * {@code <Parameter }/{@code <Dataset }/{@code <Col } 뒤 공백과 {@code <Column ... />}
 * 자기닫기가 문법이 아니라 프로토콜이다).
 */
@Controller
public class MainController {

    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    /** 서버측 데이터셋 이름. 클라이언트 전역은 gds_ 접두어이며 gds_dept 만 ds_deptList 로 이름이 다르다. */
    private static final String DS_LOGIN = "ds_login";

    private final NwasProperties props;
    private final MenuRepository menus;
    private final FixtureRepository fixtures;
    private final LoginController.SessionRegistry sessions;

    public MainController(NwasProperties props,
                          MenuRepository menus,
                          FixtureRepository fixtures,
                          LoginController.SessionRegistry sessions) {
        this.props = props;
        this.menus = menus;
        this.fixtures = fixtures;
        this.sessions = sessions;
    }

    // =================================================================== 세션 로그인

    /**
     * {@code gv_hasUserSession=="true"} 일 때 Login.xfdl 이 최초로 호출한다.
     * 응답 {@code ds_login} 1행이 {@code gds_userInfo} 로 통째로 복사된다(84컬럼).
     *
     * <p>{@code gds_userInfo} 는 {@code useclientlayout=false} 이므로
     * <b>응답의 ColumnInfo 가 컬럼을 결정</b>한다 — 84개를 정확히 실어야 한다.
     */
    @PostMapping("/main/sessionLogin.do")
    @ResponseBody
    public ResponseEntity<String> sessionLogin(HttpServletRequest request) {
        String loginId = LoginController.loginId(request);
        if (loginId == null) {
            return NexacroXmlWriter.toEntity(
                    NexacroResponse.sessionExpired("세션이 만료되었습니다. 다시 로그인해 주세요."));
        }
        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(loginDataset(request, loginId)));
    }

    /**
     * Nexacro Runtime 전용 로그인 (브라우저 경로는 RSA + JSON 인 {@code /doLogin.do} 를 쓴다).
     * args: langCd, loginId, loginPwd(<b>평문</b>), saveId.
     */
    @PostMapping("/main/login.do")
    @ResponseBody
    public ResponseEntity<String> runtimeLogin(HttpServletRequest request) {
        Map<String, String> args = args(request);
        String loginId = args.getOrDefault("loginId", "");
        String loginPwd = args.getOrDefault("loginPwd", "");

        NwasProperties.TestAccount account = props.getTestAccount();
        if (!account.getLoginId().equals(loginId) || !account.getPassword().equals(loginPwd)) {
            return NexacroXmlWriter.toEntity(
                    NexacroResponse.error(-9998, "아이디 또는 비밀번호가 올바르지 않습니다."));
        }

        HttpSession session = request.getSession(true);
        session.setAttribute(LoginController.SESSION_LOGIN_ID, loginId);
        session.setAttribute(LoginController.SESSION_USER_DIV_RCD, props.getUserDivRcd());
        session.setAttribute(LoginController.SESSION_LANGUAGE,
                LoginController.pickLanguage(args.getOrDefault("langCd", props.getLanguage())));
        session.setMaxInactiveInterval(props.getSessionTimeoutSeconds());
        sessions.register(loginId, session);

        return NexacroXmlWriter.toEntity(NexacroResponse.ok().add(loginDataset(request, loginId)));
    }

    private NexacroDataset loginDataset(HttpServletRequest request, String loginId) {
        Map<String, Object> row = fixtures.userInfo(loginId);
        HttpSession session = request.getSession(false);
        // 세션/접속 정보만 런타임 값으로 덮어쓴다. 나머지는 전부 합성값이다.
        if (session != null) {
            row.put("sessionId", session.getId());
            row.put("connectDate", String.valueOf(System.currentTimeMillis()));
        }
        row.put("connectIp", clientIp(request));
        Object div = (session == null) ? null : session.getAttribute(LoginController.SESSION_USER_DIV_RCD);
        if (div != null && !String.valueOf(div).isEmpty()) {
            // CTF: 원본 동작 그대로 (검증 없음) — 클라이언트가 hidden 으로 정한 구분자를 그대로 되돌려준다.
            row.put("userDivRcd", String.valueOf(div));
        }
        Object lang = (session == null) ? null : session.getAttribute(LoginController.SESSION_LANGUAGE);
        if (lang != null && !String.valueOf(lang).isEmpty()) {
            row.put("langCd", String.valueOf(lang));
        }
        return new NexacroDataset(DS_LOGIN, FixtureRepository.USER_INFO_COLUMNS)
                .addRow(row);
    }

    // =================================================================== 전역 데이터셋

    /**
     * 전역 데이터셋 일괄 로드(원본 10.7MB).
     *
     * <p>outds 매핑(Login.fn_main 실측):
     * <pre>
     *   gds_menu      = ds_menu        gds_cmmnCode  = ds_cmmnCode
     *   gds_popup     = ds_popup       gds_message   = ds_message
     *   gds_multiLang = ds_multiLang   gds_myMenu    = ds_myMenu
     *   gds_year      = ds_year        gds_dept      = ds_deptList   ← 이름이 다르다
     * </pre>
     *
     * <p>{@code ds_menu} 의 <b>리프 행은 folderYn 컬럼을 생략(null)해야 한다.</b>
     * 빈 문자열로 내보내면 LeftFrame 의 {@code folderYn != null} 이 참이 되어
     * 모든 리프 클릭이 접기/펴기 토글로 흡수되고 화면이 열리지 않는다.
     * {@link MenuRepository} 가 리프의 folderYn 을 null 로 두고
     * {@link NexacroXmlWriter} 가 null 컬럼을 통째로 생략한다.
     */
    @PostMapping("/main/selectMain.do")
    @ResponseBody
    public ResponseEntity<String> selectMain(HttpServletRequest request) {
        String loginId = LoginController.loginId(request);
        if (loginId == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }

        NexacroResponse res = NexacroResponse.ok()
                .add(new NexacroDataset("ds_menu", MenuRepository.COLUMNS)
                        .addRows(menus.findAll()))
                .add(new NexacroDataset("ds_cmmnCode", FixtureRepository.CMMN_CODE_COLUMNS)
                        .addRows(fixtures.commonCodes()))
                .add(new NexacroDataset("ds_popup", FixtureRepository.POPUP_COLUMNS)
                        .addRows(fixtures.popups()))
                .add(new NexacroDataset("ds_message", FixtureRepository.MESSAGE_COLUMNS)
                        .addRows(fixtures.messages()))
                .add(new NexacroDataset("ds_multiLang", FixtureRepository.MULTI_LANG_COLUMNS)
                        .addRows(fixtures.multiLang()))
                .add(new NexacroDataset("ds_myMenu", FixtureRepository.MY_MENU_COLUMNS)
                        .addRows(fixtures.myMenus()))
                .add(new NexacroDataset("ds_year", FixtureRepository.YEAR_COLUMNS)
                        .addRows(fixtures.years()))
                .add(new NexacroDataset("ds_deptList", FixtureRepository.DEPT_COLUMNS)
                        .addRow(fixtures.deptInfo()))
                // 아래 둘은 원본 outds 목록에 없어 클라이언트가 무시한다(매핑되지 않은 Dataset 은 버려진다).
                // gds_userInfo 는 sessionLogin.do 의 ds_login 으로, gds_openMenu 는 순수 클라이언트 상태로 채워진다.
                .add(new NexacroDataset("ds_userInfo", FixtureRepository.USER_INFO_COLUMNS)
                        .addRow(fixtures.userInfo(loginId)))
                .add(NexacroDataset.empty("ds_openMenu", FixtureRepository.OPEN_MENU_COLUMNS));

        return NexacroXmlWriter.toEntity(res);
    }

    /** 비로그인 상태에서만 호출된다. ssoUrl 컬럼 1개짜리 데이터셋(원본에서도 쓰는 곳이 없는 죽은 경로). */
    @PostMapping("/main/selectSsoUrl.do")
    @ResponseBody
    public ResponseEntity<String> selectSsoUrl() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("ssoUrl", "");
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_ssoUrl",
                        Collections.singletonList(kr.ac.woosuk.nwas.nexacro.NexacroColumn.string("ssoUrl")))
                        .addRow(row)));
    }

    // =================================================================== 세션 타이머

    /**
     * 세션 킵얼라이브. <b>유일하게 Nexacro 트랜잭션이 아닌</b> jQuery {@code $.ajax GET} 이다.
     *
     * <p>TopFrame.fn_setSessionTimer 는 {@code lastAccessedTime} 을 무시하고
     * {@code maxInactiveInterval}(초)만 읽어 1초씩 카운트다운한다.
     * 즉 남은 시간이 아니라 <b>세션 총 타임아웃</b>을 주면 된다(원본 7200).
     *
     * <p>GET 전용이다. POST 로 오면 Spring MVC 가 405 를 낸다(원본과 동일).
     *
     * <p><b>비인증이면 {@code {"lastAccessedTime":0,"maxInactiveInterval":0}} (46B) 를 준다.</b>
     * 원본 실측값이다(temp/raw/origin/getSessionTimer.json). 세션이 없는데 실제 타임아웃 값을
     * 흘리면 원본과 본문이 어긋날 뿐 아니라 서버 설정이 비인증자에게 노출된다.
     * 클라이언트도 이 값을 문제 삼지 않는다 — TopFrame 은 로그인 이후에만 타이머를 돌린다.
     */
    @GetMapping(value = "/main/getSessionTimer.do", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getSessionTimer(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        boolean authenticated = session != null
                && session.getAttribute(LoginController.SESSION_LOGIN_ID) != null;

        long lastAccessed;
        int maxInactive;
        if (!authenticated) {
            lastAccessed = 0L;
            maxInactive = 0;
        } else {
            lastAccessed = session.getLastAccessedTime();
            maxInactive = session.getMaxInactiveInterval();
            if (maxInactive <= 0) {
                maxInactive = props.getSessionTimeoutSeconds();
            }
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("lastAccessedTime", lastAccessed);
        body.put("maxInactiveInterval", maxInactive);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8));
        headers.setCacheControl("no-store, no-cache, must-revalidate");
        return new ResponseEntity<>(body, headers, HttpStatus.OK);
    }

    // =================================================================== 로그아웃

    /**
     * Nexacro Runtime 로그아웃, 그리고 {@code ErrorCode==-9999} 수신 시 클라이언트가 자동 호출.
     *
     * <p>GET/POST 를 모두 받아야 한다: {@code ComService.doAction} 경유면 args 3개가 붙어 POST 지만,
     * {@code Iject.transaction(this,{sController:"main/logout.do"})} 경유면 args 가 없어
     * 본문 없는 GET 이 나간다.
     */
    @RequestMapping(value = "/main/logout.do", method = {RequestMethod.GET, RequestMethod.POST})
    @ResponseBody
    public ResponseEntity<String> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object id = session.getAttribute(LoginController.SESSION_LOGIN_ID);
            if (id != null) {
                sessions.unregister(String.valueOf(id), session);
            }
            try {
                session.invalidate();
            } catch (IllegalStateException ignore) {
                // 이미 무효화됨
            }
        }
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    // =================================================================== 부가 엔드포인트

    /** TopFrame cmb_type onitemchanged. 성공 콜백에서 클라이언트가 location.reload() 한다. */
    @PostMapping("/main/changeLanguage.do")
    @ResponseBody
    public ResponseEntity<String> changeLanguage(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || session.getAttribute(LoginController.SESSION_LOGIN_ID) == null) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        String language = LoginController.pickLanguage(args(request).get("language"));
        session.setAttribute(LoginController.SESSION_LANGUAGE, language);
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /**
     * 화면을 새로 열기 직전의 접근 로그.
     * 접근로그 저장인데 <b>응답으로 gds_year 를 갱신</b>한다(outds {@code gds_year=ds_year}).
     * 실패해도 클라이언트가 조용히 무시한다.
     */
    @PostMapping("/main/savePageAccess.do")
    @ResponseBody
    public ResponseEntity<String> savePageAccess(HttpServletRequest request) {
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        String menuSeq = args(request).get("menuSeq");
        log.debug("페이지 접근: menuSeq={} user={}", menuSeq, LoginController.loginId(request));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok()
                .add(new NexacroDataset("ds_year", FixtureRepository.YEAR_COLUMNS)
                        .addRows(fixtures.years())));
    }

    /** 클라이언트 오류 로그. 실패해도 조용히 무시된다(재귀 로깅 방지). */
    @PostMapping("/main/saveLogError.do")
    @ResponseBody
    public ResponseEntity<String> saveLogError(HttpServletRequest request) {
        Map<String, String> a = args(request);
        log.warn("클라이언트 오류 로그: menuSeq={} msg={}", a.get("menuSeq"), a.get("errorMsg"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /** 엑셀 내려받기 감사 로그. 실패해도 조용히 무시된다. */
    @PostMapping("/main/saveLogExcel.do")
    @ResponseBody
    public ResponseEntity<String> saveLogExcel(HttpServletRequest request) {
        Map<String, String> a = args(request);
        log.debug("엑셀 감사 로그: menuSeq={} menuNm={}", a.get("menuSeq"), a.get("menuNm"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    /** 즐겨찾기 삭제. 성공 시 클라이언트가 gds_myMenu.deleteRow 하고 포틀릿 M03 을 다시 그린다. */
    @PostMapping("/main/deleteMyMenu.do")
    @ResponseBody
    public ResponseEntity<String> deleteMyMenu(HttpServletRequest request) {
        if (!LoginController.isLoggedIn(request)) {
            return NexacroXmlWriter.toEntity(NexacroResponse.sessionExpired(null));
        }
        // 픽스처는 읽기 전용이다. 클라이언트가 자기 gds_myMenu 행을 지우므로 화면상으로는 사라진다.
        log.debug("즐겨찾기 삭제 요청: menuSeq={}", args(request).get("menuSeq"));
        return NexacroXmlWriter.toEntity(NexacroResponse.ok());
    }

    // =================================================================== 내부 헬퍼

    /**
     * 요청 본문의 {@code <Parameters>} 를 읽어 args 를 복원한다.
     *
     * <p>{@code ComService.doAction} 이 값의 <b>공백만</b> 리터럴 {@code %20} 으로 바꿔 보내고
     * 화면 코드는 값을 작은따옴표로 감싸는 관례가 있으므로, 둘 다 되돌린다.
     */
    static Map<String, String> args(HttpServletRequest request) {
        Map<String, String> out = new LinkedHashMap<>();
        String body = readBody(request);
        if (body.isEmpty()) {
            return out;
        }
        Map<String, String> raw;
        try {
            raw = NexacroXmlReader.readParameters(body);
        } catch (IllegalArgumentException e) {
            return out;
        }
        for (Map.Entry<String, String> e : raw.entrySet()) {
            out.put(e.getKey(),
                    NexacroXmlReader.stripQuote(NexacroXmlReader.decodePercent(e.getValue())));
        }
        return out;
    }

    /**
     * 요청 본문을 UTF-8 로 읽는다.
     *
     * <p>Nexacro 는 {@code Content-Type: text/xml} 을 charset 파라미터 <b>없이</b> 보내므로
     * 메시지 컨버터에 맡기지 않고 직접 UTF-8 로 디코딩한다.
     * 컨트롤러가 본문을 여러 번 읽지 않도록 한 번 읽어 요청 속성에 캐시한다.
     */
    static String readBody(HttpServletRequest request) {
        Object cached = request.getAttribute(BODY_ATTR);
        if (cached != null) {
            return String.valueOf(cached);
        }
        String body;
        try {
            body = StreamUtils.copyToString(request.getInputStream(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            body = "";
        }
        request.setAttribute(BODY_ATTR, body);
        return body;
    }

    private static final String BODY_ATTR = "kr.ac.woosuk.nwas.RAW_BODY";

    /** 접속 IP. 프록시 헤더는 신뢰하지 않는다(실습 환경에서 로그 오염 방지). */
    private static String clientIp(HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        return (ip == null || ip.isEmpty()) ? "127.0.0.1" : ip;
    }

    /** 입력 데이터셋 파싱. 깨진 XML 이면 빈 Map. */
    static Map<String, List<Map<String, String>>> inputDatasets(HttpServletRequest request) {
        String body = readBody(request);
        if (body.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            return NexacroXmlReader.read(body);
        } catch (IllegalArgumentException e) {
            return Collections.emptyMap();
        }
    }
}
