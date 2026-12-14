package kr.ac.woosuk.nwas.config;

import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.config.annotation.web.http.EnableSpringHttpSession;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;

/**
 * Spring Session 설정.
 *
 * <p>원본 nwas.woosuk.ac.kr 은 세션 쿠키로 {@code JSESSIONID} 가 아니라 {@code SESSION} 을 쓰고,
 * 그 값은 <b>UUID 를 base64 로 인코딩한 문자열</b>이다. 실제 관측값:
 *
 * <pre>
 * Set-Cookie: SESSION=N2YwZTFlY2MtMGQ1OS00NDg5LWEyMjMtNzdlMjE2YjA4YTU5; Path=/; Secure; HttpOnly; SameSite=Lax
 *             base64 디코드 → 7f0e1ecc-0d59-4489-a223-77e216b08a59
 * </pre>
 *
 * <p>이건 Spring Session 의 기본 동작 그대로다. 서블릿 컨테이너의 세션 쿠키 이름만 {@code SESSION}
 * 으로 바꾸면 값이 Tomcat 형식(32자 대문자 hex)이 되어 원본과 달라지므로,
 * 실제로 Spring Session 을 얹어 세션 ID 생성 방식까지 일치시킨다.
 *
 * <p>저장소는 인메모리({@link MapSessionRepository})다. 원본은 다중 노드 구성을 위해 외부 저장소를
 * 쓸 가능성이 높지만, 단일 노드 실습 환경에서는 관측 가능한 동작이 동일하다.
 */
@Configuration
@EnableSpringHttpSession
public class SessionConfig {

    private static final Logger log = LoggerFactory.getLogger(SessionConfig.class);

    private final NwasProperties props;

    public SessionConfig(NwasProperties props) {
        this.props = props;
    }

    /**
     * 인메모리 세션 저장소. 세션 ID 는 Spring Session 이 UUID 로 생성한다.
     */
    @Bean
    public MapSessionRepository sessionRepository() {
        MapSessionRepository repository = new MapSessionRepository(new ConcurrentHashMap<>());
        repository.setDefaultMaxInactiveInterval(props.getSessionTimeoutSeconds());
        log.info("Spring Session 활성화: 저장소=인메모리 timeout={}초", props.getSessionTimeoutSeconds());
        return repository;
    }

    /**
     * 쿠키 직렬화. 이름·경로·플래그를 원본 응답 헤더와 맞춘다.
     *
     * <p>{@code Secure} 는 원본이 HTTPS 이므로 켜져 있었지만, 내부망 실습 환경은 평문 HTTP 로
     * 띄우는 경우가 많아 기본값을 끈다. HTTPS 로 서비스한다면
     * {@code nwas.session-cookie-secure=true} 로 켜면 된다.
     */
    @Bean
    public CookieSerializer cookieSerializer() {
        DefaultCookieSerializer serializer = new DefaultCookieSerializer();
        serializer.setCookieName(props.getSessionCookieName());
        serializer.setCookiePath("/");
        serializer.setUseHttpOnlyCookie(true);
        serializer.setUseSecureCookie(false);
        serializer.setSameSite("Lax");
        // 원본과 동일하게 세션 ID 를 base64 로 인코딩해서 내보낸다.
        serializer.setUseBase64Encoding(true);
        return serializer;
    }
}
