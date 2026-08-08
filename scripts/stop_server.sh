#!/bin/bash
echo ">>> Stopping existing application..."

# 기존에 실행 중인 Spring Boot 프로세스 찾아서 종료
CURRENT_PID=$(pgrep -f "HealthAssistant-0.0.1-SNAPSHOT.jar")

if [ -z "$CURRENT_PID" ]; then
    echo ">>> No running application found. Skipping..."
else
    echo ">>> Killing PID: $CURRENT_PID"
    kill -15 $CURRENT_PID
    sleep 5

    # 5초 후에도 안 죽었으면 강제 종료
    if pgrep -f "HealthAssistant-0.0.1-SNAPSHOT.jar" > /dev/null; then
        echo ">>> Force killing..."
        kill -9 $CURRENT_PID
    fi
    echo ">>> Application stopped."
fi
