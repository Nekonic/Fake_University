package kr.ac.woosuk.nwas.config;

import java.io.CharArrayWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.ServletOutputStream;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.ServletResponseWrapper;
import javax.servlet.WriteListener;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpServletResponseWrapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 원본(WebtoB + JEUS)의 <b>HTTP 응답 계층</b>을 바이트 단위로 재현하는 필터.
 *
 * <p>정적 파일의 본문은 이미 원본과 SHA-256 일치한다. 남은 차이는 전부 그것을 감싸는
 * 헤더·쿠키·Content-Type 표기이며, 이 필터가 그 계층을 통째로 담당한다.
 *
 * <h2>원본에서 관측된 규칙 (tools/diff_origin.py 22개 항목 실측)</h2>
 * <pre>
 *                              CORS  WMONID  Content-Language  Content-Type
 *  /main/index.do (302)         O      O        ko-KR          text/html;charset=UTF-8
 *  /login.do (200)              O      O        ko-KR          text/html; charset=UTF-8
 *  notAllowMultiWindow (200)    O      O        ko-KR          text/html; charset=UTF-8
 *  /getRsa.do (200)             O      O         -             application/json;charset=UTF-8
 *  getSessionTimer.do (200)     O      O         -             application/json;charset=UTF-8
 *  getSessionTimer.do (405)     O      O         -             text/html;charset=UTF-8  (+ Allow: GET)
 *  portlet/nx 비인증 (302)       O      O         -             text/html;charset=UTF-8
 *  404 (.do / 정적 둘 다)         -      O         -             text/html; charset=UTF-8
 *  OPTIONS preflight (200)      O      -         -             (Content-Type 없음, Allow 없음)
 *  /ui/** 정적 (WebtoB 서빙)      -      -         -             charset 파라미터 없음 + Accept-Ranges
 *  그 외 정적 (WAS 서빙)          -      -         -             ;charset=UTF-8, Accept-Ranges 없음
 *  경로탈출 WAF 차단 (200)        -      -         -             text/html
 * </pre>
 *
 * <p>정리하면 세 갈래다.
 * <ul>
 *   <li><b>CORS</b> — 정적으로 서빙된 응답과 404 를 제외한 모든 응답에 <b>고정 문자열</b>로 붙는다.
 *       Origin 요청 헤더 유무와 무관하고 반사(reflect)하지 않으며 {@code Vary} 도 붙지 않는다.
 *       즉 Spring 의 CORS 협상({@code addCorsMappings})으로는 재현할 수 없다.</li>
 *   <li><b>WMONID</b> — WebtoB 가 WAS 로 넘긴 응답에만 붙는 세션 어피니티 쿠키.
 *       WebtoB 가 직접 내려준 정적 파일과 OPTIONS 응답에는 없다.</li>
 *   <li><b>Content-Language</b> — 화면(HTML 페이지)에만 붙는다. JSON·정적·Nexacro 트랜잭션·
 *       컨테이너 오류 페이지(404/405)에는 없다.</li>
 * </ul>
 *
 * <h2>Content-Type 표기</h2>
 * <p>Tomcat 은 {@code contentType} 과 {@code characterEncoding} 을 따로 들고 있다가
 * 응답 직전에 <code>type + ";charset=" + enc</code> 로 합쳐 쓴다. 그래서 서블릿 API 만으로는
 * (1) 세미콜론 뒤 공백({@code text/html; charset=UTF-8})도,
 * (2) charset 파라미터가 아예 없는 표기({@code application/x-javascript})도 만들 수 없다.
 * 두 경우에만 코요테 응답의 {@code setContentTypeNoCharset()} 을 리플렉션으로 호출해
 * 최종 문자열을 그대로 박는다. 컨테이너가 Tomcat 이 아니거나 리플렉션이 막히면
 * 조용히 일반 {@code setContentType()} 으로 물러난다(=공백만 못 맞춘다).
 *
 * <p>본문 인코딩이 깨지지 않도록, Writer 로 쓰인 응답(=JSP)은 이 필터가 문자 버퍼에 받아
 * 직접 인코딩해서 바이트로 내보낸다. OutputStream 으로 쓰인 응답(정적 파일·JSON·XML)은
 * 버퍼링하지 않고 첫 write 직전에 헤더만 확정한다.
 *
 * <p>보안 관련: 이 필터는 응답 표기만 원본과 맞춘다. 인증·권한·경로탈출 방어를 무르게 하지 않는다.
 * 서버 지문 헤더({@code Server}, {@code X-Powered-By})는 원본과 마찬가지로 제거한다.
 */
public class OriginParityFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(OriginParityFilter.class);

    // ------------------------------------------------------------------
    // 원본 고정값
    // ------------------------------------------------------------------

    /** 원본이 Origin 헤더와 무관하게 항상 내보내는 CORS 5종. 리터럴 그대로다. */
    private static final String[][] CORS_HEADERS = {
            { "Access-Control-Allow-Origin", "*" },
            { "Access-Control-Allow-Credentials", "true" },
            { "Access-Control-Allow-Methods", "*" },
            { "Access-Control-Allow-Headers",
              "Origin, X-Requested-With, Content-Type, Accept, Authorization" },
            { "Access-Control-Max-Age", "3600" },
    };

    private static final String WMONID_COOKIE = "WMONID";
    private static final int WMONID_LENGTH = 11;
    private static final String WMONID_ALPHABET =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final long ONE_YEAR_SECONDS = 365L * 24 * 60 * 60;

    /** Set-Cookie / Last-Modified 등에 쓰는 HTTP-date. 요일·월 이름은 반드시 영문. */
    private static final DateTimeFormatter HTTP_DATE =
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
                    .withZone(ZoneOffset.UTC);

    private static final String CONTENT_LANGUAGE_VALUE = "ko-KR";

    /**
     * 원본이 <b>어떤 응답에도</b> 보내지 않는 헤더. 다운스트림이 세팅해도 흘려보낸다.
     * (서블릿 API 에는 헤더 삭제가 없으므로 set/add 시점에 가로채는 수밖에 없다)
     */
    private static final String[] SUPPRESSED_HEADERS = {
            "vary",             // Spring CORS 협상 흔적. 원본에 없다.
            "content-language", // 아래에서 경로별로 직접 결정한다.
            "server",           // 서버 지문
            "x-powered-by",
    };

    /**
     * 원본은 캐시 헤더를 어떤 응답에도 붙이지 않는다(정적 파일도 Last-Modified/ETag 로만 재검증).
     * 다만 첨부파일 다운로드 응답은 원본 대조 대상이 아니고 캐시 금지가 실제로 의미가 있어
     * {@code Content-Disposition} 이 달린 응답에서는 그대로 둔다.
     */
    private static final String[] CACHE_HEADERS = { "cache-control", "pragma", "expires" };

    /** WebtoB 가 직접 서빙하는 트리. WAS 서빙 트리와 ETag·Content-Type 규칙이 다르다. */
    private static final String WEB_SERVER_TREE = "/ui/";

    private static final String FAVICON = "/favicon.ico";

    /** Nexacro 데이터 트랜잭션 계열. 화면이 아니므로 Content-Language 가 붙지 않는다. */
    private static final String[] NON_PAGE_PREFIXES = { "/portlet/", "/nx/", "/error/" };

    /** 화면이 아닌 것이 확실한 개별 엔드포인트. */
    private static final String[] NON_PAGE_PATHS = { "/getRsa.do", "/main/getSessionTimer.do" };

    // ------------------------------------------------------------------

    /**
     * Tomcat 이 아니거나 리플렉션이 막혀 Content-Type 원문 표기를 못 쓰는 환경.
     * 한 번 실패하면 다시 시도하지 않는다.
     */
    private static volatile boolean rawContentTypeUnsupported = false;

    /** {@code /ui}, {@code /common}, {@code /nexacro}, {@code /netfunnel} — WebMvcConfig 와 동일. */
    private final String[] staticPrefixes;

    public OriginParityFilter(String... staticDirs) {
        this.staticPrefixes = new String[staticDirs.length];
        for (int i = 0; i < staticDirs.length; i++) {
            this.staticPrefixes[i] = "/" + staticDirs[i] + "/";
        }
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {

        if (!(req instanceof HttpServletRequest) || !(res instanceof HttpServletResponse)
                || alreadyWrapped(res)) {
            // FORWARD/INCLUDE 로 다시 들어온 경우엔 바깥쪽 래퍼가 이미 살아 있다.
            chain.doFilter(req, res);
            return;
        }

        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        if (isPreFlight(request)) {
            // 원본 preflight 응답: 200 + CORS 5종. 본문도, Content-Type 도, Allow 도,
            // Set-Cookie 도 없다. 애플리케이션까지 내려보내지 않고 여기서 끝낸다.
            //
            // 그냥 통과시키면 Spring 의 PreFlightHandler 가 (CORS 설정이 없으므로)
            // 403 "Invalid CORS request" 를 만들어 버린다.
            for (String[] header : CORS_HEADERS) {
                response.setHeader(header[0], header[1]);
            }
            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }

        ParityResponse wrapper = new ParityResponse(request, response, this);

        chain.doFilter(request, wrapper);

        // 예외가 빠져나가면 여기까지 오지 않는다. 그 경우 컨테이너가 오류 디스패치를 돌리고
        // 이 필터가 ERROR 디스패처로 한 번 더 실행되면서 새 래퍼로 헤더를 맞춘다.
        wrapper.finish();
    }

    /** CORS preflight 인가 (OPTIONS + Origin + Access-Control-Request-Method). */
    private static boolean isPreFlight(HttpServletRequest request) {
        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                && request.getHeader("Origin") != null
                && request.getHeader("Access-Control-Request-Method") != null;
    }

    private static boolean alreadyWrapped(ServletResponse response) {
        ServletResponse current = response;
        while (current instanceof ServletResponseWrapper) {
            if (current instanceof ParityResponse) {
                return true;
            }
            current = ((ServletResponseWrapper) current).getResponse();
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 경로 판정
    // ------------------------------------------------------------------

    boolean isStaticPath(String path) {
        if (FAVICON.equals(path)) {
            return true;
        }
        for (String prefix : staticPrefixes) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /** WebtoB 가 직접 내려주는 트리인가({@code /ui/**}). */
    static boolean isWebServerTree(String path) {
        return path.startsWith(WEB_SERVER_TREE);
    }

    private static boolean isNonPagePath(String path) {
        for (String prefix : NON_PAGE_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        for (String exact : NON_PAGE_PATHS) {
            if (exact.equals(path)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 확장자별 Content-Type. Tomcat/Spring 기본 매핑이 원본과 다른 것들을 덮어쓴다.
     *
     * <p>{@code .js} 는 서빙 주체에 따라 다르다: WebtoB({@code /ui}) 는
     * {@code application/x-javascript}, WAS({@code /common}) 는 {@code text/javascript}.
     */
    private static String staticMediaType(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".js")) {
            return isWebServerTree(path) ? "application/x-javascript" : "text/javascript";
        }
        if (lower.endsWith(".css")) {
            return "text/css";
        }
        if (lower.endsWith(".xml")) {
            return "text/xml";
        }
        if (lower.endsWith(".ico")) {
            return "image/x-icon";
        }
        return null;   // 나머지는 컨테이너 판정을 그대로 쓴다.
    }

    // ------------------------------------------------------------------
    // WMONID
    // ------------------------------------------------------------------

    /**
     * {@code WMONID=<11자 영숫자>; Expires=<현재+1년>; Path=/}
     *
     * <p>{@code Secure}/{@code HttpOnly}/{@code SameSite} 는 원본에 없다.
     * {@code response.addCookie()} 를 쓰면 Tomcat 이 {@code Max-Age} 까지 덧붙여 원본과
     * 속성 구성이 달라지므로 헤더 문자열을 직접 만든다.
     *
     * <p>값은 요청이 이미 들고 있으면 그대로 재사용한다(WebtoB 의 어피니티 동작과 같다).
     */
    private static String buildWmonidCookie(HttpServletRequest request) {
        String value = existingWmonid(request);
        if (value == null) {
            StringBuilder sb = new StringBuilder(WMONID_LENGTH);
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            for (int i = 0; i < WMONID_LENGTH; i++) {
                sb.append(WMONID_ALPHABET.charAt(rnd.nextInt(WMONID_ALPHABET.length())));
            }
            value = sb.toString();
        }
        String expires = HTTP_DATE.format(Instant.now().plusSeconds(ONE_YEAR_SECONDS));
        return WMONID_COOKIE + "=" + value + "; Expires=" + expires + "; Path=/";
    }

    private static String existingWmonid(HttpServletRequest request) {
        javax.servlet.http.Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (javax.servlet.http.Cookie cookie : cookies) {
            if (!WMONID_COOKIE.equals(cookie.getName())) {
                continue;
            }
            String value = cookie.getValue();
            if (value != null && value.length() == WMONID_LENGTH && isAlphanumeric(value)) {
                return value;
            }
        }
        return null;
    }

    private static boolean isAlphanumeric(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    // ==================================================================
    // 응답 래퍼
    // ==================================================================

    /**
     * 다운스트림이 만든 헤더를 걸러내고, 커밋 직전에 원본 규칙대로 헤더를 확정한다.
     */
    private static final class ParityResponse extends HttpServletResponseWrapper {

        private final HttpServletRequest request;

        /** 이 요청의 <b>원래</b> 경로. 포워드 중에는 getRequestURI() 가 JSP 경로로 바뀌므로 미리 잡아둔다. */
        private final String path;
        private final boolean staticPath;
        private final boolean optionsRequest;

        private CharArrayWriter charBuffer;
        private PrintWriter writer;
        private ServletOutputStream stream;
        private String bodyEncoding;
        private int drainCount;

        private boolean headersApplied;
        private int pendingStatus = -1;
        private long contentLength = -1;
        private long lastModified = -1;

        ParityResponse(HttpServletRequest request, HttpServletResponse response,
                       OriginParityFilter filter) {
            super(response);
            this.request = request;
            this.path = resolvePath(request);
            this.staticPath = filter.isStaticPath(this.path);
            this.optionsRequest = "OPTIONS".equalsIgnoreCase(request.getMethod());
        }

        private static String resolvePath(HttpServletRequest request) {
            Object errorUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
            String uri = (errorUri instanceof String) ? (String) errorUri : request.getRequestURI();
            if (uri == null) {
                return "/";
            }
            int q = uri.indexOf('?');
            return q >= 0 ? uri.substring(0, q) : uri;
        }

        // --------------------------------------------------------------
        // 헤더 가로채기
        // --------------------------------------------------------------

        private boolean suppressed(String name) {
            if (name == null) {
                return true;
            }
            String lower = name.toLowerCase(Locale.ROOT);
            for (String blocked : SUPPRESSED_HEADERS) {
                if (blocked.equals(lower)) {
                    return true;
                }
            }
            for (String cacheHeader : CACHE_HEADERS) {
                if (cacheHeader.equals(lower)) {
                    return getHeader("Content-Disposition") == null;
                }
            }
            // Accept-Ranges 는 WebtoB 가 서빙하는 /ui 트리에만 있다.
            if ("accept-ranges".equals(lower)) {
                return !isWebServerTree(this.path);
            }
            // 원본 OPTIONS 응답에는 Allow 가 없다(405 응답에는 있다).
            if ("allow".equals(lower)) {
                return this.optionsRequest;
            }
            return false;
        }

        private void remember(String name, String value) {
            if ("Content-Length".equalsIgnoreCase(name)) {
                try {
                    this.contentLength = Long.parseLong(value.trim());
                } catch (RuntimeException ignore) {
                    // 형식이 이상하면 ETag 계산에서 빠진다.
                }
            }
        }

        @Override
        public void setHeader(String name, String value) {
            if (suppressed(name)) {
                return;
            }
            remember(name, value);
            super.setHeader(name, value);
        }

        @Override
        public void addHeader(String name, String value) {
            if (suppressed(name)) {
                return;
            }
            remember(name, value);
            super.addHeader(name, value);
        }

        @Override
        public void setDateHeader(String name, long date) {
            if (suppressed(name)) {
                return;
            }
            if ("Last-Modified".equalsIgnoreCase(name)) {
                this.lastModified = date;
            }
            super.setDateHeader(name, date);
        }

        @Override
        public void addDateHeader(String name, long date) {
            if (suppressed(name)) {
                return;
            }
            if ("Last-Modified".equalsIgnoreCase(name)) {
                this.lastModified = date;
            }
            super.addDateHeader(name, date);
        }

        @Override
        public void setIntHeader(String name, int value) {
            if (suppressed(name)) {
                return;
            }
            if ("Content-Length".equalsIgnoreCase(name)) {
                this.contentLength = value;
            }
            super.setIntHeader(name, value);
        }

        @Override
        public void addIntHeader(String name, int value) {
            if (suppressed(name)) {
                return;
            }
            if ("Content-Length".equalsIgnoreCase(name)) {
                this.contentLength = value;
            }
            super.addIntHeader(name, value);
        }

        @Override
        public void setContentLength(int len) {
            this.contentLength = len;
            super.setContentLength(len);
        }

        @Override
        public void setContentLengthLong(long len) {
            this.contentLength = len;
            super.setContentLengthLong(len);
        }

        /**
         * {@code setLocale()} 은 Tomcat 이 {@code Content-Language} 를 직접 만들게 하고
         * (문자셋 매핑까지 건드린다) 그 값은 setHeader 로 가로챌 수 없다.
         * Content-Language 는 이 필터가 경로별로 결정하므로 통째로 막는다.
         */
        @Override
        public void setLocale(Locale loc) {
            // no-op
        }

        // --------------------------------------------------------------
        // 본문
        // --------------------------------------------------------------

        @Override
        public ServletOutputStream getOutputStream() throws IOException {
            if (this.writer != null) {
                throw new IllegalStateException("getWriter() 를 이미 호출했다");
            }
            if (this.stream == null) {
                this.stream = new HookedOutputStream(super.getOutputStream(), this);
            }
            return this.stream;
        }

        @Override
        public PrintWriter getWriter() throws IOException {
            if (this.stream != null) {
                throw new IllegalStateException("getOutputStream() 을 이미 호출했다");
            }
            if (this.writer == null) {
                // 헤더를 확정하는 과정에서 응답의 charset 을 지울 수 있으므로 지금 잡아둔다.
                String encoding = getCharacterEncoding();
                this.bodyEncoding = (encoding != null && !encoding.isEmpty()) ? encoding : "UTF-8";
                this.charBuffer = new CharArrayWriter(2048);
                this.writer = new PrintWriter(this.charBuffer);
            }
            return this.writer;
        }

        @Override
        public void flushBuffer() throws IOException {
            if (this.writer != null && !this.request.isAsyncStarted()) {
                // 문자 버퍼는 finish() 에서 한 번에 내보낸다. 여기서 커밋해 버리면 길이를
                // 확정할 수 없어 원본과 달리 청크 인코딩이 되고, 헤더도 더 못 고친다.
                // (ErrorPageFilter 가 매 요청 끝에 flushBuffer() 를 호출한다)
                return;
            }
            drainWriter(false);
            applyParityHeaders();
            super.flushBuffer();
        }

        @Override
        public void resetBuffer() {
            if (this.charBuffer != null) {
                this.charBuffer.reset();
            }
            super.resetBuffer();
        }

        @Override
        public void reset() {
            if (this.charBuffer != null) {
                this.charBuffer.reset();
            }
            this.headersApplied = false;
            this.contentLength = -1;
            this.lastModified = -1;
            super.reset();
        }

        @Override
        public void sendError(int sc) throws IOException {
            this.pendingStatus = sc;
            applyParityHeaders();
            super.sendError(sc);
        }

        @Override
        public void sendError(int sc, String msg) throws IOException {
            this.pendingStatus = sc;
            applyParityHeaders();
            super.sendError(sc, msg);
        }

        @Override
        public void sendRedirect(String location) throws IOException {
            this.pendingStatus = HttpServletResponse.SC_FOUND;
            applyParityHeaders();
            super.sendRedirect(location);
        }

        /** 필터 체인이 정상 종료된 뒤 호출된다. */
        void finish() throws IOException {
            drainWriter(true);
            applyParityHeaders();
        }

        /** 버퍼에 모인 문자를 인코딩해서 실제 스트림으로 내보낸다. */
        private void drainWriter(boolean last) throws IOException {
            if (this.writer == null) {
                return;
            }
            this.writer.flush();
            if (this.charBuffer.size() == 0 && this.drainCount > 0) {
                return;
            }
            byte[] body = this.charBuffer.toString().getBytes(this.bodyEncoding);
            this.charBuffer.reset();
            if (last && this.drainCount == 0 && !isCommitted()) {
                // 한 번에 다 나가는 경우에만 길이를 확정한다(청크 인코딩 회피).
                super.setContentLengthLong(body.length);
                this.contentLength = body.length;
            }
            applyParityHeaders();
            this.drainCount++;
            if (body.length > 0) {
                super.getOutputStream().write(body);
            }
        }

        // --------------------------------------------------------------
        // 헤더 확정
        // --------------------------------------------------------------

        int effectiveStatus() {
            return this.pendingStatus > 0 ? this.pendingStatus : getStatus();
        }

        /**
         * 응답 커밋 직전에 딱 한 번 실행된다. 여기서 만드는 헤더는 전부 원본 실측값 기준이다.
         */
        void applyParityHeaders() {
            if (this.headersApplied || isCommitted()) {
                return;
            }
            this.headersApplied = true;

            int status = effectiveStatus();
            // 정적 파일이 "실제로 서빙된" 응답만 WebtoB 가 직접 답한 것으로 친다.
            // 같은 경로라도 404 라면 WAS 가 오류 페이지를 만들어 내려주므로 규칙이 다르다.
            boolean servedStatic = this.staticPath
                    && (status == HttpServletResponse.SC_OK
                        || status == HttpServletResponse.SC_PARTIAL_CONTENT
                        || status == HttpServletResponse.SC_NOT_MODIFIED);

            // 1) CORS — Origin 유무와 무관한 고정값. 404 와 정적 서빙에는 붙지 않는다.
            if (!servedStatic && status != HttpServletResponse.SC_NOT_FOUND) {
                for (String[] header : CORS_HEADERS) {
                    super.setHeader(header[0], header[1]);
                }
            }

            // 2) WMONID — WAS 로 넘어간 요청에만. OPTIONS 와 정적 서빙에는 없다.
            if (!servedStatic && !this.optionsRequest && !hasWmonid()) {
                super.addHeader("Set-Cookie", buildWmonidCookie(this.request));
            }

            // 3) Content-Language — 화면(HTML)에만.
            if (wantsContentLanguage(status, servedStatic)) {
                super.setHeader("Content-Language", CONTENT_LANGUAGE_VALUE);
            }

            // 4) 정적 서빙이면 ETag 를 원본 형식으로 만든다.
            if (servedStatic) {
                applyStaticEtag();
            }

            // 5) Content-Type 최종 표기.
            applyContentType(status, servedStatic);
        }

        private boolean hasWmonid() {
            Collection<String> cookies = getHeaders("Set-Cookie");
            if (cookies == null) {
                return false;
            }
            for (String cookie : cookies) {
                if (cookie != null && cookie.startsWith(WMONID_COOKIE + "=")) {
                    return true;
                }
            }
            return false;
        }

        private boolean wantsContentLanguage(int status, boolean servedStatic) {
            if (servedStatic || this.staticPath || this.optionsRequest) {
                return false;
            }
            // 404/405 는 원본에서도 컨테이너가 만든 페이지라 로케일이 붙지 않는다.
            if (status == HttpServletResponse.SC_NOT_FOUND
                    || status == HttpServletResponse.SC_METHOD_NOT_ALLOWED) {
                return false;
            }
            if (isNonPagePath(this.path)) {
                return false;
            }
            String contentType = getContentType();
            return contentType == null
                    || contentType.toLowerCase(Locale.ROOT).startsWith("text/html");
        }

        /**
         * 원본 ETag 형식.
         * <ul>
         *   <li>WebtoB({@code /ui}) : {@code "0-<크기16진수>-<mtime초 16진수>"}</li>
         *   <li>WAS(그 외)          : {@code W/"<크기>-<mtime밀리초>"}</li>
         * </ul>
         * 둘 다 파일 크기와 mtime 만으로 만들어지므로 응답에 이미 실린
         * Content-Length / Last-Modified 로 그대로 계산한다.
         */
        private void applyStaticEtag() {
            if (this.contentLength < 0) {
                return;
            }
            long modified = this.lastModified;
            if (modified < 0) {
                modified = parseDateHeader(getHeader("Last-Modified"));
            }
            if (modified < 0 || getHeader("ETag") != null) {
                return;
            }
            long seconds = modified / 1000L;
            String etag;
            if (isWebServerTree(this.path)) {
                etag = "\"0-" + Long.toHexString(this.contentLength)
                        + "-" + Long.toHexString(seconds) + "\"";
            } else {
                etag = "W/\"" + this.contentLength + "-" + (seconds * 1000L) + "\"";
            }
            super.setHeader("ETag", etag);
        }

        private static long parseDateHeader(String value) {
            if (value == null) {
                return -1;
            }
            try {
                return Instant.from(HTTP_DATE.parse(value)).toEpochMilli();
            } catch (RuntimeException ex) {
                return -1;
            }
        }

        /**
         * 최종 Content-Type 문자열을 만든다.
         *
         * <ul>
         *   <li>{@code /ui} 정적 : charset 파라미터 없음 ({@code application/x-javascript})</li>
         *   <li>그 외 정적       : {@code ;charset=UTF-8} (공백 없음)</li>
         *   <li>HTML 페이지/404  : {@code ; charset=UTF-8} (공백 있음)</li>
         *   <li>나머지          : 컨테이너 기본 표기 그대로</li>
         * </ul>
         */
        private void applyContentType(int status, boolean servedStatic) {
            String current = getContentType();
            String desired = null;

            if (servedStatic) {
                String override = staticMediaType(this.path);
                if (override != null) {
                    desired = isWebServerTree(this.path) ? override : override + ";charset=UTF-8";
                } else if (isWebServerTree(this.path) || isHtml(current)) {
                    // WebtoB({@code /ui})는 charset 파라미터를 붙이지 않는다. 그리고 정적 경로인데
                    // text/html 이면 실제 파일이 아니라 차단/안내 페이지이고, 원본은 그때도
                    // charset 없는 text/html 로 답한다(경로탈출 WAF 차단 페이지).
                    desired = stripCharset(current);
                }
                // 그 외(이미지·폰트 등)는 WAS 가 붙인 표기를 그대로 둔다.
            } else if (isHtml(current)
                    && current.contains(";charset=")
                    && (status == HttpServletResponse.SC_OK
                        || status == HttpServletResponse.SC_NOT_FOUND)) {
                // 화면과 404 페이지만 세미콜론 뒤에 공백이 있다.
                // 리다이렉트 본문(302)과 컨테이너 405 페이지는 공백 없이 나간다.
                desired = current.replace(";charset=", "; charset=");
            }

            if (desired == null || desired.equals(current)) {
                return;
            }
            if (!setRawContentType(this, desired)) {
                // Tomcat 이 아니거나 리플렉션이 막힌 환경. 표기 공백만 포기한다.
                super.setContentType(desired);
            }
        }

        private static boolean isHtml(String contentType) {
            return contentType != null
                    && contentType.toLowerCase(Locale.ROOT).startsWith("text/html");
        }

        private static String stripCharset(String contentType) {
            if (contentType == null) {
                return null;
            }
            int semi = contentType.indexOf(';');
            return semi < 0 ? contentType : contentType.substring(0, semi).trim();
        }
    }

    // ------------------------------------------------------------------
    // 첫 write 직전에 헤더를 확정시키는 OutputStream
    // ------------------------------------------------------------------

    private static final class HookedOutputStream extends ServletOutputStream {

        private final ServletOutputStream delegate;
        private final ParityResponse owner;

        HookedOutputStream(ServletOutputStream delegate, ParityResponse owner) {
            this.delegate = delegate;
            this.owner = owner;
        }

        @Override
        public void write(int b) throws IOException {
            this.owner.applyParityHeaders();
            this.delegate.write(b);
        }

        @Override
        public void write(byte[] b) throws IOException {
            this.owner.applyParityHeaders();
            this.delegate.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            this.owner.applyParityHeaders();
            this.delegate.write(b, off, len);
        }

        @Override
        public void flush() throws IOException {
            this.owner.applyParityHeaders();
            this.delegate.flush();
        }

        @Override
        public void close() throws IOException {
            this.owner.applyParityHeaders();
            this.delegate.close();
        }

        @Override
        public boolean isReady() {
            return this.delegate.isReady();
        }

        @Override
        public void setWriteListener(WriteListener listener) {
            this.delegate.setWriteListener(listener);
        }
    }

    // ------------------------------------------------------------------
    // Content-Type 문자열 직접 쓰기 (Tomcat 전용, 실패해도 무해)
    // ------------------------------------------------------------------

    /**
     * Tomcat 은 {@code Content-Type} 헤더를 항상
     * <code>type + ";charset=" + encoding</code> 으로 재조립한다
     * ({@code org.apache.coyote.Response#getContentType}). 그래서 서블릿 API 로는
     * 세미콜론 뒤 공백도, charset 없는 표기도 만들 수 없다.
     *
     * <p>{@code setContentTypeNoCharset()} 은 문자열을 그대로 필드에 박아 넣고,
     * charset 을 비워두면 뒤에 아무것도 붙지 않는다. 이 두 단계로 최종 표기를 확정한다.
     * 본문 인코딩은 이 시점에 이미 끝나 있거나(문자 버퍼는 필터가 직접 인코딩한다)
     * 바이트로 쓰이므로 charset 을 비워도 깨지지 않는다.
     *
     * @return 실제로 적용했으면 true
     */
    private static boolean setRawContentType(HttpServletResponse response, String raw) {
        if (rawContentTypeUnsupported) {
            return false;
        }
        try {
            Object coyote = coyoteResponse(response);
            if (coyote == null) {
                rawContentTypeUnsupported = true;
                return false;
            }
            Class<?> type = coyote.getClass();
            Method setCharacterEncoding = type.getMethod("setCharacterEncoding", String.class);
            Method setContentTypeNoCharset = type.getMethod("setContentTypeNoCharset", String.class);
            setCharacterEncoding.invoke(coyote, new Object[] { null });
            setContentTypeNoCharset.invoke(coyote, raw);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            rawContentTypeUnsupported = true;
            log.info("Content-Type 원문 표기를 적용할 수 없는 컨테이너다. 표기 공백은 포기한다: {}",
                    ex.toString());
            return false;
        }
    }

    /** 래퍼 체인을 풀어 Tomcat 의 {@code org.apache.coyote.Response} 를 찾는다. */
    private static Object coyoteResponse(ServletResponse response) throws ReflectiveOperationException {
        ServletResponse current = response;
        while (current instanceof ServletResponseWrapper) {
            current = ((ServletResponseWrapper) current).getResponse();
        }
        Class<?> facadeType = current.getClass();
        if (!facadeType.getName().startsWith("org.apache.catalina.connector.")) {
            return null;
        }
        Field field = facadeType.getDeclaredField("response");
        field.setAccessible(true);
        Object catalinaResponse = field.get(current);
        if (catalinaResponse == null) {
            return null;
        }
        Method getCoyoteResponse = catalinaResponse.getClass().getMethod("getCoyoteResponse");
        return getCoyoteResponse.invoke(catalinaResponse);
    }
}
