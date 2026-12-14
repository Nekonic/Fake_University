package kr.ac.woosuk.nwas;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

/**
 * 외부 Tomcat 9 (WAR) 배포용 부트스트랩.
 *
 * <p>{@code web.xml} 없이 서블릿 3.0 {@code ServletContainerInitializer} 경로로
 * Spring 컨텍스트를 올린다. {@code maven-war-plugin} 의
 * {@code failOnMissingWebXml=false} 설정과 짝을 이룬다.
 */
public class ServletInitializer extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
        return application.sources(NwasApplication.class);
    }
}
