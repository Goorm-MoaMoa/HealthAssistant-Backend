# Amazon Corretto 21 LTS 기반의 공식 프로덕션 컨테이너 이미지 (CVE-2026-114938 패치 반영)
FROM amazoncorretto:21 AS runtime

WORKDIR /app

# 보안 강화를 위한 비루트(non-root) 실행 계정 생성 (Amazon Linux 2023 minimal 환경 shadow-utils 패키지 설치)
RUN yum install -y shadow-utils && \
    groupadd -r appgroup && \
    useradd -r -g appgroup -d /app appuser && \
    yum clean all && \
    rm -rf /var/cache/yum

# 빌드된 Spring Boot 실행 JAR 복사
COPY build/libs/HealthAssistant-0.0.1-SNAPSHOT.jar /app/app.jar

# 디렉토리 소유권 설정
RUN chown -R appuser:appgroup /app

USER appuser

EXPOSE 8080

# Fargate 컨테이너 메모리 인식 및 가비지 컬렉션 최적화
ENV SPRING_PROFILES_ACTIVE=prod
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:+UseG1GC"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
