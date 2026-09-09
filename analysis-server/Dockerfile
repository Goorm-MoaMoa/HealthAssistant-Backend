# 경량화된 Python 3.11 슬림 이미지
FROM python:3.11-slim

WORKDIR /app

# 보안을 위한 비루트 사용자 생성
RUN groupadd -r appgroup && useradd -r -g appgroup -d /app appuser

# 의존성 패키지 설치
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# 애플리케이션 소스코드 복사
COPY . .

RUN chown -R appuser:appgroup /app

USER appuser

EXPOSE 5000

ENV PORT=5000
ENV PYTHONUNBUFFERED=1

# Gunicorn WSGI 프로덕션 서버 실행
CMD ["gunicorn", "-w", "2", "-b", "0.0.0.0:5000", "--timeout", "30", "app:app"]
