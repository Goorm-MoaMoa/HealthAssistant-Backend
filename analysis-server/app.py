"""
HealthAssistant AI 분석 Flask API 서버
Spring Boot 백엔드에서 RestClient로 호출하여 건강 데이터 분석 결과를 수신합니다.

사용법:
  개발: python app.py
  운영: gunicorn -w 2 -b 0.0.0.0:5000 app:app
"""

import os
import logging
from datetime import datetime

from flask import Flask, request, jsonify
from analyzer import analyze_health_data

app = Flask(__name__)

# 로깅 설정
logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
)
logger = logging.getLogger(__name__)

# 내부 통신 비밀키 (Spring Boot의 AnalysisClient에서 X-Internal-Secret 헤더로 전송)
INTERNAL_SECRET = os.environ.get("ANALYSIS_SECRET", "my-super-secret-key")


@app.before_request
def verify_internal_secret():
    """내부 통신 비밀키 검증 — 외부에서의 무단 호출 차단"""
    if request.endpoint == "health_check":
        return  # 헬스체크는 비밀키 없이 허용

    secret = request.headers.get("X-Internal-Secret", "")
    if secret != INTERNAL_SECRET:
        logger.warning(
            "Unauthorized request from %s (path: %s)",
            request.remote_addr,
            request.path,
        )
        return jsonify({"error": "Unauthorized", "message": "Invalid secret key"}), 401


@app.route("/analyze", methods=["POST"])
def analyze():
    """
    건강 데이터 분석 API

    Request Body (JSON):
      {
        "userEmail": "user@example.com",
        "targetDate": "2026-08-13",
        "activeCalories": 320,
        "sleepDurationMinutes": 380,
        "avgHeartRate": 72,
        "weight": 68.5,
        "bodyFatPercentage": 22.3,
        "skeletalMuscleMass": 28.1
      }

    Response Body (JSON):
      {
        "fatigueScore": 45,
        "fatigueLevel": "MODERATE",
        "sleepStatus": "FAIR",
        "activityStatus": "GOOD",
        "heartRateStatus": "NORMAL",
        "bodyStatus": "GOOD",
        "mainFactors": "수면 시간 다소 부족",
        "analysisSummary": "...",
        "recommendationSummary": "..."
      }
    """
    data = request.get_json()
    if not data:
        return jsonify({"error": "Bad Request", "message": "JSON body is required"}), 400

    user_email = data.get("userEmail", "unknown")
    logger.info("분석 요청 수신: 유저=%s, 날짜=%s", user_email, data.get("targetDate"))

    try:
        result = analyze_health_data(data)
        logger.info(
            "분석 완료: 유저=%s, 피로도=%d점(%s)",
            user_email,
            result["fatigueScore"],
            result["fatigueLevel"],
        )
        return jsonify(result), 200

    except Exception as e:
        logger.error("분석 실패: 유저=%s, 오류=%s", user_email, str(e))
        return jsonify({"error": "Analysis Failed", "message": str(e)}), 500


@app.route("/health", methods=["GET"])
def health_check():
    """분석 서버 헬스체크 (Spring Boot 또는 모니터링 용도)"""
    return jsonify({
        "status": "UP",
        "service": "HealthAssistant Analysis Server",
        "timestamp": datetime.now().isoformat(),
    }), 200


if __name__ == "__main__":
    port = int(os.environ.get("PORT", 5000))
    logger.info("HealthAssistant 분석 서버 시작 (Port: %d)", port)
    app.run(host="0.0.0.0", port=port, debug=False)
