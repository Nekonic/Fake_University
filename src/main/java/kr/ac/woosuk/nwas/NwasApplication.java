package kr.ac.woosuk.nwas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 우석대 통합정보시스템(nwas.woosuk.ac.kr) 재현 - 내부망 CTF 실습 환경 진입점.
 *
 * <p>패키징은 WAR 이고 정상 배포 경로는 Tomcat 9 의 {@code webapps/ROOT.war} 이지만,
 * 개발 중에는 {@code mvn spring-boot:run} 이나 {@code java -jar target/ROOT.war} 로도
 * 이 클래스를 통해 임베디드 Tomcat 으로 기동된다.
 *
 * <p>주의: 이 애플리케이션은 어떤 경우에도 원본 사이트로 네트워크 요청을 보내지 않는다.
 * 모든 응답은 {@code temp/site} 의 정적 스냅샷과 합성 픽스처로만 구성된다.
 */
@SpringBootApplication
public class NwasApplication {

    public static void main(String[] args) {
        SpringApplication.run(NwasApplication.class, args);
    }
}
