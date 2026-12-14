package kr.ac.woosuk.nwas.controller;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import kr.ac.woosuk.nwas.config.NwasProperties;
import kr.ac.woosuk.nwas.crypto.RsaKeyService;

/**
 * 로그인 · 셸 진입 · 다중창 차단 페이지.
 *
 * <p>원본 흐름(ANALYSIS 2절 / login.js):
 * <pre>
 *   GET  /main/index.do   비로그인 → 302 /login.do?userDivRcd=   (로그인 HTML 은 login.do 가 낸다)
 *                         로그인   → Nexacro 셸(shell.jsp)
 *   GET  /login.do        로그인 HTML (login.jsp)
 *   GET  /getRsa.do       {"rsaExponent","rsaModulus","errorCode":"0"}   ※ 비인증 공개
 *   POST /doLogin.do      {loginId, loginPwd(RSA hex), confirmFlag, language} → JSON
 *   POST /main/index.do   mainFrm submit 착지점 (userDivRcd / returnUrl)
 *   GET  /main/notAllowMultiWindow.do  다중창 차단 랜딩(서버 검증 없음)
 * </pre>
 *
 * <p>여기 담긴 CTF 재현 결함(새로 심은 것이 아니라 원본 그대로):
 * <ul>
 *   <li>{@code getRsa.do} 비인증 공개</li>
 *   <li>{@code confirmFlag=Y} 만으로 타 세션 강제 종료(소유권 검증 없음)</li>
 *   <li>{@code returnUrl} 무검증(오픈 리다이렉트 / 폼 액션 하이재킹)</li>
 *   <li>{@code userDivRcd} 클라이언트 hidden 값을 그대로 신뢰</li>
 * </ul>
 */
@Controller
public class LoginController {

    private static final Logger log = LoggerFactory.getLogger(LoginController.class);

    // --- 세션 속성 키 (다른 컨트롤러도 이 상수를 쓴다) ---------------------------------
    /** 로그인 아이디(학번). 존재 여부가 곧 인증 여부다. */
    public static final String SESSION_LOGIN_ID = "NWAS_LOGIN_ID";
    /** gv_userDivRcd. 클라이언트 hidden 값으로 덮어쓰인다 — CTF: 원본 동작 그대로 (검증 없음) */
    public static final String SESSION_USER_DIV_RCD = "NWAS_USER_DIV_RCD";
    /** gv_language. changeLanguage.do 가 갱신한다. */
    public static final String SESSION_LANGUAGE = "NWAS_LANGUAGE";

    private final NwasProperties props;
    private final RsaKeyService rsa;
    private final SessionRegistry sessions;

    public LoginController(NwasProperties props, RsaKeyService rsa, SessionRegistry sessions) {
        this.props = props;
        this.rsa = rsa;
        this.sessions = sessions;
    }

    // =================================================================== 셸 진입

    /**
     * 비로그인이면 로그인 페이지로, 로그인 상태면 Nexacro 셸.
     *
     * <p>원본은 같은 URL 에서 두 HTML(4.5KB / 297KB)을 분기해 냈지만,
     * 실측된 리다이렉트 경로({@code /login.do?userDivRcd=})를 그대로 따른다.
     */
    @GetMapping("/main/index.do")
    public String indexGet(HttpServletRequest request,
                           @RequestParam(name = "menuSeq", required = false) String menuSeq,
                           @RequestParam(name = "param", required = false) String param,
                           @RequestParam(name = "returnUrl", required = false) String returnUrl,
                           Model model) {
        if (!isLoggedIn(request)) {
            // CTF: 원본 동작 그대로 (검증 없음)
            // 딥링크로 진입해 튕긴 경우 returnUrl 을 그대로 로그인 페이지까지 실어 나른다.
            return "redirect:/login.do?userDivRcd=" + appendReturnUrl(returnUrl);
        }
        fillShellModel(request, model, menuSeq, param);
        return "shell";
    }

    /**
     * 로그인 성공 후 {@code #mainFrm} 이 POST 로 착지하는 지점.
     *
     * <p>login.js 는 {@code returnUrl} 이 있으면 <b>폼 action 자체를 그 값으로 갈아치우므로</b>
     * 정상 흐름에서는 이 핸들러에 returnUrl 이 도달하지 않는다. 그래도 원본 서버는 값을
     * 검증하지 않으므로 여기서도 검증 없이 그대로 리다이렉트한다.
     */
    @PostMapping("/main/index.do")
    public String indexPost(HttpServletRequest request,
                            @RequestParam(name = "userDivRcd", required = false, defaultValue = "") String userDivRcd,
                            @RequestParam(name = "returnUrl", required = false, defaultValue = "") String returnUrl,
                            @RequestParam(name = "menuSeq", required = false) String menuSeq,
                            @RequestParam(name = "param", required = false) String param,
                            Model model) {
        if (!isLoggedIn(request)) {
            return "redirect:/login.do?userDivRcd=" + appendReturnUrl(returnUrl);
        }

        // CTF: 원본 동작 그대로 (검증 없음)
        // 권한 구분자를 클라이언트 hidden 필드에서 받아 세션 값을 덮어쓴다.
        // MainFrame 의 포틀릿 선택 / TopFrame 관리자 버튼 / MDI 탭 우클릭 메뉴가 전부 이 값만 본다.
        if (!userDivRcd.trim().isEmpty()) {
            request.getSession().setAttribute(SESSION_USER_DIV_RCD, userDivRcd.trim());
        }

        // CTF: 원본 동작 그대로 (검증 없음) — 스킴/호스트/경로를 일절 확인하지 않는다.
        if (!returnUrl.trim().isEmpty()) {
            return "redirect:" + returnUrl.trim();
        }

        fillShellModel(request, model, menuSeq, param);
        return "shell";
    }

    // =================================================================== 로그인 페이지

    /**
     * 로그인 HTML. 세션 타이머가 0 이 되면 TopFrame 이 여기로 {@code location.href} 한다.
     */
    @GetMapping("/login.do")
    public String loginPage(HttpServletRequest request,
                            @RequestParam(name = "language", required = false) String language,
                            @RequestParam(name = "returnUrl", required = false) String returnUrl,
                            Model model) {
        model.addAttribute("siteTitle", props.getSiteTitle());
        model.addAttribute("siteUrl", props.getAppUrl());
        model.addAttribute("portalUrl", props.getPortalUrl());
        model.addAttribute("language", pickLanguage(language != null ? language : props.getLanguage()));
        model.addAttribute("resourceVersion", String.valueOf(System.currentTimeMillis()));
        // CTF: 원본 동작 그대로 (검증 없음)
        // JSP 는 HTML 이스케이프만 하고 값 자체는 검증하지 않는다.
        if (returnUrl != null && !returnUrl.trim().isEmpty()) {
            model.addAttribute("returnUrl", returnUrl.trim());
        }
        return "login";
    }

    /** 브라우저 로그아웃 실제 경로. TopFrame.btn_logout / Iject.Html5.logoutH 가 여기로 이동한다. */
    @GetMapping("/logout.do")
    public String logoutPage(HttpServletRequest request) {
        invalidate(request);
        return "redirect:/login.do";
    }

    // =================================================================== RSA 공개키

    /**
     * 로그인 페이지 전용 RSA 공개키.
     *
     * <p>CTF: 원본 동작 그대로 (검증 없음) — 인증 검사가 전혀 없는 공개 엔드포인트다.
     *
     * <p>규약(temp/raw/getRsa.json 실측):
     * <ul>
     *   <li>키 순서 {@code rsaExponent, rsaModulus, errorCode} 유지</li>
     *   <li>모든 값이 <b>문자열</b>. login.js 가 {@code errorCode !== "0"} 로 strict 비교한다</li>
     *   <li>성공 응답에 {@code errorMsg} 키는 없다</li>
     *   <li>{@code Content-Type: application/json} 필수 (jQuery 1.8.2 가 이걸 보고 파서를 고른다)</li>
     *   <li>jQuery {@code $.ajax GET} 은 캐시버스터를 붙이지 않으므로 {@code no-store} 필수</li>
     * </ul>
     */
    @GetMapping("/getRsa.do")
    @ResponseBody
    public ResponseEntity<Map<String, String>> getRsa() {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("rsaExponent", rsa.getExponentHex());
        body.put("rsaModulus", rsa.getModulusHex());
        body.put("errorCode", "0");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType(MediaType.APPLICATION_JSON, java.nio.charset.StandardCharsets.UTF_8));
        headers.setCacheControl("no-store, no-cache, must-revalidate");
        headers.setPragma("no-cache");
        return new ResponseEntity<>(body, headers, org.springframework.http.HttpStatus.OK);
    }

    // =================================================================== 로그인 처리

    /**
     * 로그인. <b>인증 실패에도 반드시 HTTP 200</b> 이어야 한다 —
     * login.js 의 {@code $.ajax error} 핸들러가 4xx/5xx 를 전부
     * "로그인 처리중 오류가 발생하였습니다." 로 뭉개 errorMsg 가 화면에 못 나온다.
     *
     * <p>errorCode 는 전부 문자열이다(숫자 0 으로 내보내면 {@code 0 !== "0"} 이라 로그인이 전멸한다).
     * <ul>
     *   <li>{@code "0"}  성공 → login.js 가 mainFrm 을 submit</li>
     *   <li>{@code "1"}  복호화 실패 → alert 후 {@code location.reload(true)} 로 키 재발급</li>
     *   <li>{@code "-1"} 중복 로그인 → confirm → {@code confirmFlag="Y"} 로 재시도</li>
     *   <li>그 외 → 단순 alert</li>
     * </ul>
     */
    @PostMapping(value = "/doLogin.do", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, String> doLogin(
            @RequestParam(name = "loginId", required = false, defaultValue = "") String loginId,
            @RequestParam(name = "loginPwd", required = false, defaultValue = "") String loginPwd,
            // 원본 <input type="hidden" id="confirmFlag"/> 에는 name 도 value 도 없다 → 빈 값으로 온다.
            @RequestParam(name = "confirmFlag", required = false, defaultValue = "") String confirmFlag,
            @RequestParam(name = "language", required = false, defaultValue = "ko") String language,
            HttpServletRequest request) {

        String id = loginId.trim();

        String plain;
        try {
            plain = rsa.decrypt(loginPwd);
        } catch (RuntimeException e) {
            // jsbn 이 만든 hex 는 길이가 가변(252~256자)이라 정규화 실패도 여기로 온다.
            log.debug("RSA 복호화 실패 (loginId={}): {}", id, e.getMessage());
            return json("1", "암호화 오류가 발생하였습니다.");
        }

        NwasProperties.TestAccount account = props.getTestAccount();
        boolean ok = account.getLoginId().equals(id) && account.getPassword().equals(plain);
        if (!ok) {
            return json("9", "아이디 또는 비밀번호가 올바르지 않습니다.");
        }

        HttpSession current = request.getSession(false);
        String currentId = (current == null) ? null : current.getId();

        // CTF: 원본 동작 그대로 (클라이언트 플래그만으로 타 세션 강제 종료)
        // confirmFlag 는 사용자가 자유롭게 조작 가능한 값이고, 서버는 "그 세션이 정말
        // 이 사람 것인가" 를 확인하지 않는다. 아이디만 맞으면 남의 세션을 끊을 수 있다.
        HttpSession other = sessions.find(id, currentId);
        if (other != null) {
            if (!"Y".equals(confirmFlag)) {
                return json("-1", "이미 로그인된 사용자입니다. 기존 접속을 종료하고 로그인하시겠습니까?");
            }
            sessions.invalidate(id, other);
        }

        // 로그인 성공 응답 시점에 Set-Cookie 가 나가야 뒤이은 POST /main/index.do 가 인증 상태가 된다.
        HttpSession session = request.getSession(true);
        session.setAttribute(SESSION_LOGIN_ID, id);
        session.setAttribute(SESSION_USER_DIV_RCD, props.getUserDivRcd());
        session.setAttribute(SESSION_LANGUAGE, pickLanguage(language));
        session.setMaxInactiveInterval(props.getSessionTimeoutSeconds());
        sessions.register(id, session);

        log.info("로그인 성공: {} (session={})", id, session.getId());
        return json("0", null);
    }

    // =================================================================== 다중창 차단

    /**
     * 다중창 차단 랜딩 페이지.
     *
     * <p>CTF: 원본 동작 그대로 (검증 없음) — 판정은 전적으로 {@code /common/js/nexacro.js} 의
     * 쿠키({@code FV_MULTI_PREVENT_COOKIE_KEY}) + {@code setInterval} 로 이뤄진다.
     * 서버는 이 페이지만 서빙하고 쿠키를 읽지도 쓰지도 않는다.
     */
    @GetMapping("/main/notAllowMultiWindow.do")
    public String notAllowMultiWindow() {
        return "notAllowMultiWindow";
    }

    // =================================================================== 내부 헬퍼

    /** 셸 렌더링에 필요한 initialData 를 채운다. */
    private void fillShellModel(HttpServletRequest request, Model model, String menuSeq, String param) {
        HttpSession session = request.getSession(false);
        model.addAttribute("siteTitle", props.getSiteTitle());
        model.addAttribute("operEnv", props.getOperEnv());
        model.addAttribute("uiPath", props.getUiPath());
        model.addAttribute("language", sessionLanguage(session));
        model.addAttribute("appUrl", props.getAppUrl());
        model.addAttribute("reportUrl", props.getReportUrl());
        model.addAttribute("hasUserSession", "true");
        model.addAttribute("userDivRcd", userDivRcd(session));
        model.addAttribute("checkSugangNetfunnel", String.valueOf(props.isCheckSugangNetfunnel()));
        model.addAttribute("initMenuSeq", menuSeq == null ? "" : menuSeq);
        model.addAttribute("initParam", param == null ? "" : param);
        model.addAttribute("resourceVersion", String.valueOf(System.currentTimeMillis()));
    }

    private String userDivRcd(HttpSession session) {
        Object v = (session == null) ? null : session.getAttribute(SESSION_USER_DIV_RCD);
        return (v == null || String.valueOf(v).isEmpty()) ? props.getUserDivRcd() : String.valueOf(v);
    }

    private String sessionLanguage(HttpSession session) {
        Object v = (session == null) ? null : session.getAttribute(SESSION_LANGUAGE);
        return (v == null || String.valueOf(v).isEmpty()) ? props.getLanguage() : String.valueOf(v);
    }

    /** 원본 로그인 페이지 {@code <select id="language">} 의 어휘로 제한. */
    static String pickLanguage(String language) {
        if (language == null) {
            return "ko";
        }
        String v = language.trim().toLowerCase(java.util.Locale.ROOT);
        return ("ko".equals(v) || "en".equals(v) || "jp".equals(v) || "cn".equals(v)) ? v : "ko";
    }

    private static String appendReturnUrl(String returnUrl) {
        if (returnUrl == null || returnUrl.trim().isEmpty()) {
            return "";
        }
        try {
            return "&returnUrl=" + java.net.URLEncoder.encode(returnUrl.trim(), "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return "";
        }
    }

    private static Map<String, String> json(String errorCode, String errorMsg) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("errorCode", errorCode);
        if (errorMsg != null) {
            m.put("errorMsg", errorMsg);
        }
        return m;
    }

    /** 세션 존재 + 로그인 아이디 보유 여부. */
    public static boolean isLoggedIn(HttpServletRequest request) {
        HttpSession s = request.getSession(false);
        return s != null && s.getAttribute(SESSION_LOGIN_ID) != null;
    }

    /** 세션의 로그인 아이디. 비로그인이면 null. */
    public static String loginId(HttpServletRequest request) {
        HttpSession s = request.getSession(false);
        Object v = (s == null) ? null : s.getAttribute(SESSION_LOGIN_ID);
        return (v == null) ? null : String.valueOf(v);
    }

    private void invalidate(HttpServletRequest request) {
        HttpSession s = request.getSession(false);
        if (s == null) {
            return;
        }
        Object id = s.getAttribute(SESSION_LOGIN_ID);
        if (id != null) {
            sessions.unregister(String.valueOf(id), s);
        }
        try {
            s.invalidate();
        } catch (IllegalStateException ignore) {
            // 이미 무효화됨
        }
    }

    // =================================================================== 세션 레지스트리

    /**
     * 로그인 아이디 → 세션 매핑. 중복 로그인 감지와 강제 종료에만 쓴다.
     *
     * <p>원본은 Spring Session 의 {@code SessionRegistry} 를 썼다. 여기서는 저장소 구현체를
     * 붙이지 않았으므로(단일 노드 실습 환경) 인메모리 맵으로 같은 효과만 낸다.
     */
    @Component
    public static class SessionRegistry {

        private final Map<String, HttpSession> byLoginId = new ConcurrentHashMap<>();

        void register(String loginId, HttpSession session) {
            if (loginId != null && session != null) {
                byLoginId.put(loginId, session);
            }
        }

        /**
         * {@code loginId} 로 이미 열려 있는 <b>다른</b> 세션. 없으면 null.
         * 이미 무효화된 세션은 조회하면서 정리한다.
         */
        HttpSession find(String loginId, String excludeSessionId) {
            HttpSession s = byLoginId.get(loginId);
            if (s == null) {
                return null;
            }
            try {
                String id = s.getId();
                s.getCreationTime();   // 무효화된 세션이면 IllegalStateException
                if (id.equals(excludeSessionId)) {
                    return null;
                }
                return s;
            } catch (IllegalStateException stale) {
                byLoginId.remove(loginId, s);
                return null;
            }
        }

        void invalidate(String loginId, HttpSession session) {
            byLoginId.remove(loginId, session);
            try {
                session.invalidate();
            } catch (IllegalStateException ignore) {
                // 이미 무효화됨
            }
        }

        void unregister(String loginId, HttpSession session) {
            byLoginId.remove(loginId, session);
        }

        /** 진단용 스냅샷. */
        public Map<String, HttpSession> snapshot() {
            return Collections.unmodifiableMap(byLoginId);
        }
    }
}
