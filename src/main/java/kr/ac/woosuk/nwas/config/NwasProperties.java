package kr.ac.woosuk.nwas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * {@code application.yml} 의 {@code nwas.*} 설정 바인딩.
 *
 * <p>여기 담기는 값들은 대부분 원본 {@code /main/index.do} 셸의 인라인 스크립트가
 * {@code initialData} 로 주입하던 전역 변수(ANALYSIS 3절)에 그대로 대응한다.
 *
 * <pre>
 *   siteTitle           -> gv_siteTitle
 *   appUrl              -> gv_appUrl
 *   reportUrl           -> gv_reportUrl
 *   uiPath              -> fn_initNexacro({ uiPath: ... })
 *   language            -> gv_language
 *   operEnv             -> gv_operEnv / fn_initNexacro({ operEnv: ... })
 *   userDivRcd          -> gv_userDivRcd
 *   checkSugangNetfunnel-> gv_checkSugangNetfunnel
 * </pre>
 *
 * <p>단일 빈({@code nwasProperties})으로 등록되므로 다른 모듈은 타입 주입하면 된다.
 */
@Component
@ConfigurationProperties(prefix = "nwas")
public class NwasProperties {

    /** 수집된 원본 정적 리소스 루트 (도커: {@code /app/static}). */
    private String staticRoot;

    /** gv_siteTitle. mainframe.set_titletext / TopFrame 로고 툴팁에 쓰인다. */
    private String siteTitle = "우석대학교 - 통합정보시스템";

    /** gv_appUrl. Lib/comReport.xjs.js 가 참조한다. */
    private String appUrl = "http://localhost:8080";

    /** 로그인 페이지 인라인 전역 _PORTAL_URL_. */
    private String portalUrl = "http://localhost:8080";

    /** gv_reportUrl. application_onload 가 services["reporturl"].url 로 세팅한다. */
    private String reportUrl = "http://localhost:8080/rd/";

    /** fn_initNexacro 의 uiPath. FV_UI_PATH 로 들어가 nexacro 프로젝트 base URL 이 된다. */
    private String uiPath = "/ui";

    /** gv_language. Login.cbo_lang / TopFrame.cmb_type 초기값. */
    private String language = "ko";

    /**
     * gv_operEnv.
     * "production" 이면 ErrorMsg 마스킹 + NetFunnel 실호출,
     * "local" 이면 다중창 차단이 꺼진다. 기본값 "development" 는 그 중간이다.
     */
    private String operEnv = "development";

    /**
     * gv_userDivRcd. CC00501=학생 / CC00502=교직원 / CC00511 / CC00521 / CC00509.
     * 원본은 이 값을 클라이언트 hidden 으로 노출하고 그대로 신뢰한다.
     * CTF: 원본 동작 그대로 (검증 없음)
     */
    private String userDivRcd = "CC00501";

    /** gv_checkSugangNetfunnel. */
    private boolean checkSugangNetfunnel = false;

    /** 서블릿 세션 쿠키 이름. 원본과 동일하게 SESSION (JSESSIONID 아님). */
    private String sessionCookieName = "SESSION";

    /** 세션 유휴 타임아웃(초). getSessionTimer.do 의 maxInactiveInterval 로도 쓰인다. */
    private int sessionTimeoutSeconds = 7200;

    /** 실습용 합성 계정. */
    private TestAccount testAccount = new TestAccount();

    /** 실습용 합성 계정 (개인정보 아님). */
    public static class TestAccount {
        private String loginId = "20240001";
        private String password = "test1234";

        public String getLoginId() {
            return loginId;
        }

        public void setLoginId(String loginId) {
            this.loginId = loginId;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public String getStaticRoot() {
        return staticRoot;
    }

    public void setStaticRoot(String staticRoot) {
        this.staticRoot = staticRoot;
    }

    public String getSiteTitle() {
        return siteTitle;
    }

    public void setSiteTitle(String siteTitle) {
        this.siteTitle = siteTitle;
    }

    public String getAppUrl() {
        return appUrl;
    }

    public void setAppUrl(String appUrl) {
        this.appUrl = appUrl;
    }

    public String getPortalUrl() {
        return portalUrl;
    }

    public void setPortalUrl(String portalUrl) {
        this.portalUrl = portalUrl;
    }

    public String getReportUrl() {
        return reportUrl;
    }

    public void setReportUrl(String reportUrl) {
        this.reportUrl = reportUrl;
    }

    public String getUiPath() {
        return uiPath;
    }

    public void setUiPath(String uiPath) {
        this.uiPath = uiPath;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getOperEnv() {
        return operEnv;
    }

    public void setOperEnv(String operEnv) {
        this.operEnv = operEnv;
    }

    public String getUserDivRcd() {
        return userDivRcd;
    }

    public void setUserDivRcd(String userDivRcd) {
        this.userDivRcd = userDivRcd;
    }

    public boolean isCheckSugangNetfunnel() {
        return checkSugangNetfunnel;
    }

    public void setCheckSugangNetfunnel(boolean checkSugangNetfunnel) {
        this.checkSugangNetfunnel = checkSugangNetfunnel;
    }

    public String getSessionCookieName() {
        return sessionCookieName;
    }

    public void setSessionCookieName(String sessionCookieName) {
        this.sessionCookieName = sessionCookieName;
    }

    public int getSessionTimeoutSeconds() {
        return sessionTimeoutSeconds;
    }

    public void setSessionTimeoutSeconds(int sessionTimeoutSeconds) {
        this.sessionTimeoutSeconds = sessionTimeoutSeconds;
    }

    public TestAccount getTestAccount() {
        return testAccount;
    }

    public void setTestAccount(TestAccount testAccount) {
        this.testAccount = testAccount;
    }
}
