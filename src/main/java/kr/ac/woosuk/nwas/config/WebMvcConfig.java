package kr.ac.woosuk.nwas.config;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.DispatcherType;
import javax.servlet.ServletContext;
import javax.servlet.SessionCookieConfig;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.io.Resource;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * 정적 리소스 서빙 · 응답 계층 원본 대조 필터 · 세션 쿠키 설정.
 *
 * <p>{@code @EnableWebMvc} 는 절대 붙이지 않는다 (Spring Boot 자동설정을 죽인다).
 *
 * <p>CORS 와 공통 응답 헤더는 여기서 만들지 않는다. 원본은 Origin 을 반사하지도,
 * {@code Vary} 를 붙이지도 않기 때문에 Spring 의 CORS 협상({@code addCorsMappings})으로는
 * 재현할 수 없다. 응답 헤더 계층 전체를 {@link OriginParityFilter} 가 담당한다.
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private static final Logger log = LoggerFactory.getLogger(WebMvcConfig.class);

    /**
     * 원본 경로 구조 그대로 노출하는 디렉터리.
     * <ul>
     *   <li>{@code /ui}        - Nexacro 화면정의(.xfdl.js) · 런타임 · 테마</li>
     *   <li>{@code /common}    - 로그인 페이지용 css/js/image/font (jquery, rsa.js …)</li>
     *   <li>{@code /nexacro}   - NexacroN_client_license.xml</li>
     *   <li>{@code /netfunnel} - netfunnel.js (operEnv != production 이면 실제로는 안 쓰임)</li>
     * </ul>
     */
    private static final String[] STATIC_DIRS = { "ui", "common", "nexacro", "netfunnel" };

    /**
     * 원본 정적 파일의 Last-Modified (epoch 초).
     *
     * <p>스냅샷 수집기는 파일 내용만 가져오고 mtime 은 수집 시각으로 남긴다. 그런데 원본의
     * {@code Last-Modified} 와 {@code ETag} 는 둘 다 파일 크기와 mtime 으로만 만들어지므로
     * (ETag 형식은 {@link OriginParityFilter} 참고), mtime 을 원본 값으로 돌려놓지 않으면
     * 두 헤더가 영원히 어긋난다. 여기 있는 값은 원본 응답에서 실측한 것이며
     * (tools/diff_origin.py 대조 항목), 나머지 파일은 수집 시각을 그대로 둔다.
     */
    private static final Map<String, Long> ORIGIN_MTIMES = originMtimes();

    private static Map<String, Long> originMtimes() {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("favicon.ico", 1672720240L);                                  // 2023-01-03 04:30:40 GMT
        m.put("common/css/login.css", 1672720238L);                         // 2023-01-03 04:30:38 GMT
        m.put("common/js/login.js", 1672720240L);                           // 2023-01-03 04:30:40 GMT
        m.put("nexacro/NexacroN_client_license.xml", 1787535546L);          // 2026-08-24 01:39:06 GMT
        m.put("ui/AppMainFrame.xadl.js", 1787535521L);                      // 2026-08-24 01:38:41 GMT
        m.put("ui/nexacrolib/framework/Framework.js", 1787535521L);         // 2026-08-24 01:38:41 GMT
        m.put("ui/_resource_/_theme_/appTeal/theme_chrome.css", 1787535541L); // 2026-08-24 01:39:01 GMT
        return m;
    }

    private final NwasProperties props;
    private final Path staticRoot;

    public WebMvcConfig(NwasProperties props) {
        this.props = props;
        String configured = props.getStaticRoot();
        if (configured == null || configured.trim().isEmpty()) {
            throw new IllegalStateException(
                    "nwas.static-root 가 비어 있다. application.yml 또는 NWAS_STATIC_ROOT 환경변수로 "
                            + "수집된 원본 리소스 디렉터리(temp/site 또는 /app/static)를 지정해야 한다.");
        }
        this.staticRoot = Paths.get(configured.trim()).toAbsolutePath().normalize();
    }

    // ------------------------------------------------------------------
    // 정적 리소스
    // ------------------------------------------------------------------

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (!Files.isDirectory(staticRoot)) {
            log.error("정적 리소스 루트가 존재하지 않는다: {} (nwas.static-root / NWAS_STATIC_ROOT 확인)", staticRoot);
        } else {
            log.info("정적 리소스 루트: {}", staticRoot);
        }

        for (String dir : STATIC_DIRS) {
            Path target = staticRoot.resolve(dir);
            registry.addResourceHandler("/" + dir + "/**")
                    .addResourceLocations(toLocation(target, true))
                    // .xfdl.js / .xadl.js 요청에는 ?ver=<timestamp> 가 붙는다.
                    // Spring 은 쿼리스트링을 경로에서 제외하므로 그대로 파일을 내려준다.
                    //
                    // Cache-Control 은 붙이지 않는다. 원본은 정적 파일에 캐시 헤더를 전혀
                    // 보내지 않고 Last-Modified / ETag 로만 재검증시킨다.
                    // Last-Modified 는 ResourceHttpRequestHandler 가 파일 mtime 으로 세팅하고,
                    // ETag 는 OriginParityFilter 가 원본 형식으로 만들어 붙인다.
                    .resourceChain(false)
                    .addResolver(new SandboxedPathResourceResolver(staticRoot));
        }

        // Iject.Html5.setFavicon() 이 <link rel="shortcut icon" href="/favicon.ico"> 를 심는다.
        registry.addResourceHandler("/favicon.ico")
                .addResourceLocations(toLocation(staticRoot, true))
                .resourceChain(false)
                .addResolver(new SandboxedPathResourceResolver(staticRoot));
    }

    /**
     * 스냅샷 정적 파일의 mtime 을 원본 값으로 되돌린다.
     *
     * <p>{@link #ORIGIN_MTIMES} 에 실측값이 있는 파일만 손대고, 내용은 건드리지 않는다
     * (SHA-256 대조에 영향 없음). 읽기 전용 볼륨이면 조용히 넘어간다.
     */
    @Bean
    public ApplicationRunner originMtimeRestorer() {
        return args -> {
            int restored = 0;
            for (Map.Entry<String, Long> entry : ORIGIN_MTIMES.entrySet()) {
                Path file = staticRoot.resolve(entry.getKey());
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                FileTime origin = FileTime.fromMillis(entry.getValue() * 1000L);
                try {
                    if (!origin.equals(Files.getLastModifiedTime(file))) {
                        Files.setLastModifiedTime(file, origin);
                        restored++;
                    }
                } catch (IOException | SecurityException ex) {
                    log.warn("정적 파일 mtime 을 원본 값으로 되돌리지 못했다: {} ({})",
                            file, ex.getMessage());
                }
            }
            if (restored > 0) {
                log.info("정적 파일 {}개의 mtime 을 원본 Last-Modified 로 되돌렸다", restored);
            }
        };
    }

    // ------------------------------------------------------------------
    // 응답 계층 원본 대조
    // ------------------------------------------------------------------

    /**
     * CORS · WMONID · Content-Language · ETag · Content-Type 표기를 원본과 맞추는 필터.
     *
     * <p>순서가 중요하다. {@link Ordered#HIGHEST_PRECEDENCE} 로 가장 바깥에 두어야
     * <ul>
     *   <li>Spring Session 이 발급하는 {@code SESSION} 쿠키,</li>
     *   <li>{@code ErrorPageFilter} 가 안쪽에서 포워드하는 404/405 오류 페이지,</li>
     *   <li>DispatcherServlet 이 {@code setLocale()} 로 흘리는 {@code Content-Language}</li>
     * </ul>
     * 가 전부 이 필터의 응답 래퍼를 통과한다. 컨테이너가 직접 오류 디스패치를 도는 경우까지
     * 덮으려고 {@code ERROR} 디스패처에도 등록한다(중복 래핑은 필터가 스스로 걸러낸다).
     */
    @Bean
    public FilterRegistrationBean<OriginParityFilter> originParityFilter() {
        FilterRegistrationBean<OriginParityFilter> registration =
                new FilterRegistrationBean<>(new OriginParityFilter(STATIC_DIRS));
        registration.setName("originParityFilter");
        registration.addUrlPatterns("/*");
        registration.setDispatcherTypes(EnumSet.of(DispatcherType.REQUEST, DispatcherType.ERROR));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    private static String toLocation(Path path, boolean directory) {
        String uri = path.toUri().toString();
        if (directory && !uri.endsWith("/")) {
            uri = uri + "/";
        }
        return uri;
    }

    /**
     * 경로 탈출 방어.
     *
     * <p>Spring 의 {@link PathResourceResolver} 도 location 하위인지 검사하지만,
     * (1) 인코딩된 {@code ..} 를 요청 단계에서 먼저 거르고
     * (2) 최종 해석된 실제 파일 경로가 static-root 밖이면 거부한다.
     * 이 방어는 CTF 의도와 무관한 임의 파일 읽기를 막기 위한 것이며,
     * 원본 결함 재현 대상이 아니다.
     */
    private static final class SandboxedPathResourceResolver extends PathResourceResolver {

        private final Path root;

        private SandboxedPathResourceResolver(Path root) {
            this.root = root;
            // allowedLocations 는 ResourceHttpRequestHandler.initAllowedLocations() 가
            // 핸들러에 등록된 location 으로 자동 채워준다.
        }

        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            if (isTraversal(resourcePath)) {
                log.warn("정적 리소스 경로 탈출 시도 차단: {}", resourcePath);
                return null;
            }
            Resource resource = super.getResource(resourcePath, location);
            if (resource == null) {
                return null;
            }
            try {
                Path resolved = Paths.get(resource.getURI()).toAbsolutePath().normalize();
                if (!resolved.startsWith(root)) {
                    log.warn("static-root 밖의 파일 접근 차단: {}", resolved);
                    return null;
                }
            } catch (Exception ex) {
                return null;
            }
            return resource;
        }

        private static boolean isTraversal(String resourcePath) {
            if (resourcePath == null) {
                return true;
            }
            String candidate = resourcePath;
            // 이중 인코딩(%252e%252e)까지 풀어서 검사한다. 실제 경로 해석에는 쓰지 않는다.
            for (int i = 0; i < 2; i++) {
                try {
                    candidate = URLDecoder.decode(candidate, StandardCharsets.UTF_8.name());
                } catch (Exception ex) {
                    return true;
                }
            }
            candidate = candidate.replace('\\', '/');
            if (candidate.indexOf('\0') >= 0) {
                return true;
            }
            // 정확 매핑(/favicon.ico)일 때 pathWithinMapping 이 선행 슬래시를 달고 온다.
            while (candidate.startsWith("/")) {
                candidate = candidate.substring(1);
            }
            if (candidate.isEmpty()) {
                return true;
            }
            return candidate.equals("..")
                    || candidate.startsWith("../")
                    || candidate.contains("/../")
                    || candidate.endsWith("/..");
        }
    }

    // ------------------------------------------------------------------
    // 서버 지문
    // ------------------------------------------------------------------

    /**
     * 임베디드 Tomcat 으로 기동할 때 서버 지문이 새지 않게 한다.
     *
     * <p>Tomcat 9 는 기본적으로 {@code Server} 헤더를 보내지 않지만,
     * 애플리케이션이나 필터가 넣은 값은 그대로 나간다.
     * {@code serverRemoveAppProvidedValues=true} 가 그것까지 제거한다.
     *
     * <p>외부 Tomcat(WAR) 배포에서는 이 커스터마이저가 호출되지 않는다.
     * 그쪽은 컨테이너 기본값(= Server 헤더 없음)에 의존한다.
     */
    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> tomcatFingerprintCustomizer() {
        return factory -> factory.addConnectorCustomizers(
                connector -> connector.setProperty("serverRemoveAppProvidedValues", "true"));
    }

    // ------------------------------------------------------------------
    // 세션
    // ------------------------------------------------------------------

    /**
     * 세션 쿠키 이름/타임아웃을 서블릿 컨텍스트에 직접 적용한다.
     *
     * <p>{@code server.servlet.session.*} 는 임베디드 컨테이너에만 적용되므로,
     * 외부 Tomcat 9 에 WAR 로 올렸을 때도 원본과 같은 값이 되도록 여기서 한 번 더 세팅한다.
     * 원본 세션 쿠키 이름은 {@code SESSION}(Spring Session 흔적)이고
     * {@code getSessionTimer.do} 의 {@code maxInactiveInterval} 은 7200 이다.
     */
    @Bean
    public ServletContextInitializer nwasSessionServletContextInitializer() {
        return (ServletContext servletContext) -> {
            int minutes = Math.max(1, props.getSessionTimeoutSeconds() / 60);
            try {
                servletContext.setSessionTimeout(minutes);
            } catch (IllegalStateException ex) {
                log.warn("세션 타임아웃을 설정하지 못했다 (이미 초기화됨): {}", ex.getMessage());
            }
            try {
                // 원본과 동일한 SESSION 쿠키는 Spring Session(SessionConfig)이 발급한다.
                // 여기서 같은 이름을 쓰면 컨테이너 쿠키와 겹치므로 건드리지 않고,
                // 경로·플래그만 맞춰 둔다. (Spring Session 이 요청을 감싸므로 실제로는
                // 컨테이너 세션이 생성되지 않아 이 쿠키가 나갈 일은 거의 없다)
                SessionCookieConfig cookie = servletContext.getSessionCookieConfig();
                cookie.setPath("/");
                cookie.setHttpOnly(true);
                // 내부망 http 실습 환경이므로 Secure 는 켜지 않는다.
                cookie.setSecure(false);
            } catch (IllegalStateException ex) {
                log.warn("세션 쿠키를 설정하지 못했다 (이미 초기화됨): {}", ex.getMessage());
            }
            log.info("세션 설정 적용: 컨테이너 timeout={}분, SESSION 쿠키는 Spring Session 이 발급", minutes);
        };
    }

    // ------------------------------------------------------------------
    // 메시지 컨버터
    // ------------------------------------------------------------------

    /**
     * Nexacro 런타임은 {@code Content-Type: text/xml} 을 charset 파라미터 <b>없이</b> 보낸다.
     * {@link StringHttpMessageConverter} 기본 charset 은 ISO-8859-1 이라 그대로 두면
     * 요청 본문의 한글이 깨진다. 읽기·쓰기 모두 UTF-8 로 강제한다.
     */
    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        for (HttpMessageConverter<?> converter : converters) {
            if (converter instanceof StringHttpMessageConverter) {
                ((StringHttpMessageConverter) converter).setDefaultCharset(StandardCharsets.UTF_8);
            }
        }
    }
}
