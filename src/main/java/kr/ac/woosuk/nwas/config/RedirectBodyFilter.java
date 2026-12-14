package kr.ac.woosuk.nwas.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpServletResponseWrapper;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 302 응답을 원본 WAS(JEUS) 형식으로 맞춘다.
 *
 * <p>두 가지를 바꾼다.
 * <ol>
 *   <li><b>본문</b> — Tomcat 은 {@code sendRedirect} 에 본문을 붙이지 않아 0바이트가 나가지만,
 *       원본은 {@code temp/raw/origin/redirect302.html} (870B) 을 항상 함께 보낸다.</li>
 *   <li><b>절대 Location</b> — Tomcat 9 는 {@code useRelativeRedirects} 기본값이 true 라
 *       {@code Location: /login.do?userDivRcd=} 처럼 상대 경로를 보낸다. 원본은 절대 URL 이다.
 *       하드코딩된 원본 호스트가 아니라 <b>요청의 scheme + Host</b> 로 만든다 —
 *       그래야 localhost·컨테이너·리버스프록시 어디에 올려도 자기 자신을 가리킨다.</li>
 * </ol>
 *
 * <p>{@code sendRedirect} 를 가로채는 방식이라 {@code "redirect:"} 뷰든 컨테이너가 내는
 * 디렉터리 리다이렉트든 전부 같은 형식으로 나간다(원본 WAS 도 그렇다).
 *
 * <p>Location 값은 검증하지 않는다 — {@code returnUrl} 오픈 리다이렉트는 원본 결함이고
 * 그대로 재현 대상이다. 다만 그 값이 <b>본문 HTML 속성</b>에 들어가므로 거기서만
 * 이스케이프한다(원본에 없던 XSS 를 새로 만들지 않기 위함).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RedirectBodyFilter extends OncePerRequestFilter {

    /** 원본 응답의 앞부분. 마지막 {@code <a href="} 까지. */
    private static final String BODY_HEAD =
            "<head><title>The document has been moved.</title><!--style> <H1 {font-family:Courier,Tahoma,Arial,sa"
            + "ns-serif;color:white;background-color:#525D76;font-size:22px;} H2 {font-family:Courier,Tahoma,Arial,"
            + "sans-serif;color:white;background-color:#525D76;font-size:16px;} H3 {font-family:Courier,Tahoma,Aria"
            + "l,sans-serif;color:white;background-color:#525D76;font-size:14px;} BODY {font-family:Courier,Tahoma,"
            + "Arial,sans-serif;color:black;background-color:white;} B {font-family:Courier,Tahoma,Arial,sans-serif"
            + ";color:white;background-color:#525D76;} P {font-family:Courier,Tahoma,Arial,sans-serif;background:wh"
            + "ite;color:black;font-size:12px;}A {color : black;}A.name {color : black;}HR {color : #525D76;}></sty"
            + "le-->"
            + "\r\n"
            + "</head>\r\n"
            + "<body><h1>The document has been moved.</h1>\r\n"
            + "The document has been moved. <a href=\"";

    /** 원본 응답의 뒷부분. {@code "} 부터 끝까지. */
    private static final String BODY_TAIL =
            "\">here</a>.<p>\r\n"
            + "</body>\r\n";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        chain.doFilter(request, new JeusRedirectResponse(request, response));
    }

    /** 오류 디스패치까지 한 번 더 감쌀 필요는 없다(오류 응답은 리다이렉트하지 않는다). */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }

    // ------------------------------------------------------------------

    private static final class JeusRedirectResponse extends HttpServletResponseWrapper {

        private final HttpServletRequest request;

        private JeusRedirectResponse(HttpServletRequest request, HttpServletResponse response) {
            super(response);
            this.request = request;
        }

        @Override
        public void sendRedirect(String location) throws IOException {
            if (isCommitted()) {
                // 이미 나간 응답에는 손댈 수 없다. 컨테이너 기본 동작(IllegalStateException)에 맡긴다.
                super.sendRedirect(location);
                return;
            }
            String absolute = toAbsolute(request, location);
            byte[] body = (BODY_HEAD + escape(absolute) + BODY_TAIL).getBytes(StandardCharsets.UTF_8);

            resetBuffer();
            setStatus(HttpServletResponse.SC_MOVED_TEMPORARILY);
            setHeader("Location", absolute);
            setContentType("text/html");
            setContentLength(body.length);
            getOutputStream().write(body);
            getOutputStream().flush();
        }
    }

    // ------------------------------------------------------------------

    /**
     * 리다이렉트 대상을 요청 기준 절대 URL 로 만든다.
     *
     * <p>이미 스킴이 붙어 있으면(오픈 리다이렉트 포함) 그대로 둔다 — 원본도 그렇다.
     */
    static String toAbsolute(HttpServletRequest request, String location) {
        String loc = (location == null) ? "" : location;
        if (hasScheme(loc)) {
            return loc;
        }
        String base = baseUrl(request);
        if (loc.startsWith("//")) {                       // 프로토콜 상대 URL
            return request.getScheme() + ":" + loc;
        }
        if (loc.startsWith("/")) {
            return base + loc;
        }
        if (loc.isEmpty()) {
            return base + request.getRequestURI();
        }
        return base + currentDirectory(request) + loc;    // 상대 경로
    }

    /** {@code scheme:} 로 시작하는지. RFC 3986 의 scheme 문법을 따른다. */
    private static boolean hasScheme(String loc) {
        int colon = loc.indexOf(':');
        if (colon <= 0) {
            return false;
        }
        for (int i = 0; i < colon; i++) {
            char c = loc.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (i > 0 && ((c >= '0' && c <= '9') || c == '+' || c == '-' || c == '.'));
            if (!ok) {
                return false;
            }
        }
        // "/path:with:colon" 같은 경로는 스킴이 아니다.
        int slash = loc.indexOf('/');
        return slash < 0 || slash > colon;
    }

    /** {@code http://host[:port]} — 요청의 Host 헤더 기준이라 배포 위치를 따라간다. */
    private static String baseUrl(HttpServletRequest request) {
        String url = request.getRequestURL().toString();
        int schemeEnd = url.indexOf("://");
        if (schemeEnd < 0) {
            return request.getScheme() + "://" + request.getServerName();
        }
        int pathStart = url.indexOf('/', schemeEnd + 3);
        return (pathStart < 0) ? url : url.substring(0, pathStart);
    }

    /** 현재 요청 URI 의 디렉터리 부분({@code /a/b/c.do} → {@code /a/b/}). */
    private static String currentDirectory(HttpServletRequest request) {
        String uri = request.getRequestURI();
        int slash = (uri == null) ? -1 : uri.lastIndexOf('/');
        return (slash < 0) ? "/" : uri.substring(0, slash + 1);
    }

    /** href 속성값 이스케이프. 본문에만 적용하고 Location 헤더 값은 건드리지 않는다. */
    private static String escape(String v) {
        StringBuilder sb = new StringBuilder(v.length() + 16);
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case '&':  sb.append("&amp;");  break;
                case '<':  sb.append("&lt;");   break;
                case '>':  sb.append("&gt;");   break;
                case '"':  sb.append("&quot;"); break;
                case '\'': sb.append("&#39;");  break;
                default:   sb.append(c);
            }
        }
        return sb.toString();
    }
}
