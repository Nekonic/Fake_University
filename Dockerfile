# ===========================================================================
# 우석대 통합정보시스템(nwas.woosuk.ac.kr) 재현 - 내부망 CTF 실습 환경
#
# 호스트에 maven/JDK 가 없어도 되도록 빌드·실행을 전부 컨테이너 안에서 한다.
#   1) maven:3.9-eclipse-temurin-17  : ROOT.war 빌드
#   2) tomcat:9.0-jre17-temurin      : webapps/ROOT.war 로 배포 (루트 컨텍스트 필수)
#
# 루트 컨텍스트가 필수인 이유:
#   Iject.appOnload() 가 svcurl 을 `${location.protocol}//${location.host}/` 로
#   덮어쓰기 때문에 모든 .do 호출이 "/main/selectMain.do" 처럼 루트 절대경로로 나간다.
#   서브패스에 배포하면 전부 404 가 된다.
# ===========================================================================

# --------------------------------------------------------------------------
# 1단계: 빌드
# --------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /build

# 의존성 캐시 레이어 분리: pom.xml 만 먼저 복사해 받아 둔다.
# 소스만 바뀐 재빌드에서는 이 레이어가 그대로 재사용된다.
COPY pom.xml ./
RUN mvn -B -ntp -DskipTests dependency:go-offline \
    || echo "[warn] dependency:go-offline 부분 실패 - package 단계에서 나머지를 받는다"

COPY src ./src
RUN mvn -B -ntp -DskipTests clean package \
    && test -f target/ROOT.war

# --------------------------------------------------------------------------
# 2단계: 실행
# --------------------------------------------------------------------------
FROM tomcat:9.0-jre17-temurin

# 기본 예제 웹앱(ROOT/docs/examples/manager/host-manager) 제거.
# examples 는 알려진 XSS 데모를 포함하므로 실습 환경에 남겨두지 않는다.
RUN rm -rf /usr/local/tomcat/webapps/* /usr/local/tomcat/webapps.dist

COPY --from=build /build/target/ROOT.war /usr/local/tomcat/webapps/ROOT.war

# 수집된 원본 정적 스냅샷(약 18MB, 249파일). WebMvcConfig 가 여기서 서빙한다.
# 경로 구조는 원본 그대로 유지한다: /ui, /common, /nexacro, /netfunnel, /favicon.ico
COPY temp/site /app/static

ENV NWAS_STATIC_ROOT=/app/static \
    TZ=Asia/Seoul \
    LANG=C.UTF-8
# SecureRandom.getInstanceStrong() 이 컨테이너에서 /dev/random 고갈로 멈추는 것을 예방.
# (RsaKeyService 는 new SecureRandom() 을 쓰지만 안전판으로 남겨 둔다)
ENV CATALINA_OPTS="-Djava.security.egd=file:/dev/./urandom -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Seoul"

EXPOSE 8080

CMD ["catalina.sh", "run"]
