#!/bin/bash
echo ">>> Starting new application..."

# SDKMAN 환경 로드 (Java 23 경로 활성화)
source /home/ubuntu/.sdkman/bin/sdkman-init.sh

# 환경변수 로드 (DB_PASSWORD 등)
if [ -f /home/ubuntu/app/env.properties ]; then
    source /home/ubuntu/app/env.properties
fi

# JAR 파일 백그라운드 실행
nohup java -jar /home/ubuntu/app/HealthAssistant-0.0.1-SNAPSHOT.jar \
    --spring.profiles.active=prod \
    > /home/ubuntu/app/app.log 2>&1 &

echo ">>> Application started with PID: $!"
echo ">>> Waiting for health check..."

# 서버가 완전히 뜰 때까지 최대 60초 대기
for i in $(seq 1 60); do
    sleep 1
    HTTP_STATUS=$(curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/api/health-check 2>/dev/null)
    if [ "$HTTP_STATUS" = "200" ]; then
        echo ">>> Health check passed! Application is running."
        exit 0
    fi
done

echo ">>> WARNING: Health check did not pass within 60 seconds."
exit 1
