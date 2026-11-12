"""
HealthAssistant AI 분석 서버
건강 데이터(수면, 활동량, 심박수, 인바디)를 종합 분석하여
피로도 점수 및 맞춤형 코칭 추천을 제공합니다.
(Google Gemini AI 연동 및 룰 기반 자동 Fallback 아키텍처)
"""
import json
import logging
import os
import urllib.error
import urllib.request

LOG = logging.getLogger("analyzer")
GEMINI_API_KEY = os.environ.get("GEMINI_API_KEY")
GEMINI_MODEL = os.environ.get("GEMINI_MODEL", "gemini-3.1-flash-lite")


def analyze_health_data(data: dict) -> dict:
    """
    건강 데이터를 종합 분석하여 피로도 점수, 상태 평가, 추천 요약을 반환합니다.

    가중치 배분:
      - 수면 분석: 30%
      - 활동량 분석: 25%
      - 심박수 분석: 20%
      - 체성분 분석: 25% (인바디 데이터가 있을 때)
    """
    fatigue_score = 0
    main_factors = []

    # ── 1. 수면 분석 (30% 가중치) ──
    sleep_minutes = data.get("sleepDurationMinutes") or 0
    if sleep_minutes < 240:  # 4시간 미만
        fatigue_score += 30
        sleep_status = "POOR"
        main_factors.append("심각한 수면 부족 (4시간 미만)")
    elif sleep_minutes < 300:  # 5시간 미만
        fatigue_score += 25
        sleep_status = "POOR"
        main_factors.append("수면 부족 (5시간 미만)")
    elif sleep_minutes < 420:  # 7시간 미만
        fatigue_score += 15
        sleep_status = "FAIR"
        main_factors.append("수면 시간 다소 부족")
    else:
        fatigue_score += 0
        sleep_status = "GOOD"

    # ── 2. 활동량 분석 (25% 가중치) ──
    calories = data.get("activeCalories") or 0
    if calories < 100:
        fatigue_score += 25
        activity_status = "POOR"
        main_factors.append("활동량 매우 부족")
    elif calories < 200:
        fatigue_score += 15
        activity_status = "FAIR"
        main_factors.append("활동량 다소 부족")
    elif calories < 500:
        fatigue_score += 5
        activity_status = "GOOD"
    else:
        fatigue_score += 0
        activity_status = "GOOD"

    # ── 3. 심박수 분석 (20% 가중치) ──
    heart_rate = data.get("avgHeartRate") or 70
    if heart_rate > 100:
        fatigue_score += 20
        heart_rate_status = "ABNORMAL"
        main_factors.append(f"안정 시 심박수 높음 ({heart_rate}bpm)")
    elif heart_rate < 50:
        fatigue_score += 15
        heart_rate_status = "ABNORMAL"
        main_factors.append(f"안정 시 심박수 낮음 ({heart_rate}bpm)")
    elif heart_rate > 85:
        fatigue_score += 10
        heart_rate_status = "FAIR"
    else:
        heart_rate_status = "NORMAL"

    # ── 4. 체성분 분석 (25% 가중치) ──
    body_fat = data.get("bodyFatPercentage")
    skeletal_muscle = data.get("skeletalMuscleMass")
    weight = data.get("weight")

    if body_fat is not None:
        if body_fat > 35:
            fatigue_score += 25
            body_status = "POOR"
            main_factors.append(f"체지방률 높음 ({body_fat}%)")
        elif body_fat > 28:
            fatigue_score += 15
            body_status = "FAIR"
            main_factors.append(f"체지방률 다소 높음 ({body_fat}%)")
        elif body_fat < 10:
            fatigue_score += 10
            body_status = "FAIR"
            main_factors.append(f"체지방률 낮음 ({body_fat}%)")
        else:
            body_status = "GOOD"
    else:
        body_status = "UNKNOWN"

    # ── 피로도 점수 보정 (0~100 범위 제한) ──
    fatigue_score = max(0, min(100, fatigue_score))

    # ── 피로도 등급 결정 ──
    if fatigue_score >= 80:
        fatigue_level = "DANGER"
    elif fatigue_score >= 60:
        fatigue_level = "HIGH"
    elif fatigue_score >= 40:
        fatigue_level = "MODERATE"
    else:
        fatigue_level = "NORMAL"

    # ── 분석 요약 및 추천 조언 생성 (Gemini AI 연동 + 룰 기반 Fallback) ──
    gemini_result = None
    if GEMINI_API_KEY:
        gemini_result = _generate_with_gemini(
            data, fatigue_score, fatigue_level, sleep_status, activity_status,
            heart_rate_status, body_status, main_factors
        )

    if gemini_result:
        analysis_summary = gemini_result["analysisSummary"]
        recommendation_summary = gemini_result["recommendationSummary"]
    else:
        # 규칙 기반 기본 요약 생성 (기존 로직 100% 보존 - 안전한 Fallback 엔진)
        analysis_summary = _generate_analysis_summary(
            fatigue_score, fatigue_level, sleep_status, activity_status,
            heart_rate_status, body_status, sleep_minutes, calories, heart_rate
        )
        recommendation_summary = _generate_recommendation(
            sleep_status, activity_status, heart_rate_status, body_status,
            fatigue_score
        )

    return {
        "fatigueScore": fatigue_score,
        "fatigueLevel": fatigue_level,
        "sleepStatus": sleep_status,
        "activityStatus": activity_status,
        "heartRateStatus": heart_rate_status,
        "bodyStatus": body_status,
        "mainFactors": ", ".join(main_factors) if main_factors else "특이사항 없음",
        "analysisSummary": analysis_summary,
        "recommendationSummary": recommendation_summary,
    }


def _generate_with_gemini(
    data: dict,
    score: int,
    level: str,
    sleep_status: str,
    activity_status: str,
    heart_rate_status: str,
    body_status: str,
    main_factors: list,
    api_key: str = None
) -> dict:
    """Google Gemini AI API를 호출하여 자연스럽고 전문적인 건강 코칭 요약을 생성합니다."""
    key = api_key or os.environ.get("GEMINI_API_KEY") or GEMINI_API_KEY
    if not key:
        return None

    model = os.environ.get("GEMINI_MODEL") or GEMINI_MODEL
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
    headers = {
        "Content-Type": "application/json",
        "x-goog-api-key": key,
    }

    sleep_min = data.get("sleepDurationMinutes") or 0
    calories = data.get("activeCalories") or 0
    hr = data.get("avgHeartRate") or 70
    weight = data.get("weight")
    body_fat = data.get("bodyFatPercentage")
    muscle = data.get("skeletalMuscleMass")

    prompt = f"""당신은 전문 디지털 헬스케어 AI 코치입니다.
사용자의 건강 측정 데이터와 산출된 지표를 종합 분석하여 맞춤형 코칭 요약을 JSON으로 작성하세요.

[측정 데이터 및 분석 지표]
- 종합 피로도 점수: {score}점 ({level} 등급)
- 수면 시간: {sleep_min}분 ({sleep_min // 60}시간 {sleep_min % 60}분, 상태: {sleep_status})
- 활동 소모 칼로리: {calories}kcal (상태: {activity_status})
- 안정 시 심박수: {hr}bpm (상태: {heart_rate_status})
- 체성분: 체중 {weight}kg, 체지방률 {body_fat}%, 골격근량 {muscle}kg (상태: {body_status})
- 주요 영향 요인: {', '.join(main_factors) if main_factors else '특이사항 없음'}

[지침]
1. analysisSummary: 오늘의 전반적인 컨디션과 수면/활동/심박 상태를 요약한 2문장의 친절하고 전문적인 분석 요약
2. recommendationSummary: 사용자가 오늘 바로 실천할 수 있는 현실적이고 구체적인 행동 가이드 2문장
3. 반드시 아래 JSON 형식만 반환하세요:
{{
  "analysisSummary": "분석 요약 내용",
  "recommendationSummary": "추천 조언 내용"
}}"""

    payload = {
        "contents": [
            {
                "parts": [
                    {"text": prompt}
                ]
            }
        ],
        "generationConfig": {
            "responseMimeType": "application/json",
            "temperature": 0.3
        }
    }

    try:
        req = urllib.request.Request(
            url,
            data=json.dumps(payload).encode("utf-8"),
            headers=headers,
            method="POST"
        )
        with urllib.request.urlopen(req, timeout=20) as response:
            res_data = json.loads(response.read().decode("utf-8"))
            candidate = res_data.get("candidates", [])[0]
            text = candidate.get("content", {}).get("parts", [])[0].get("text", "")
            parsed = json.loads(text)
            if "analysisSummary" in parsed and "recommendationSummary" in parsed:
                LOG.info("Gemini AI (%s) 코칭 요약 생성 완료", model)
                return parsed
    except Exception as exc:
        LOG.warning("Gemini AI API 호출 실패 (%s). 규칙 기반 룰 엔진으로 안전 폴백(Fallback).", exc)

    return None


def _generate_analysis_summary(
    score, level, sleep, activity, heart, body,
    sleep_min, calories, hr
):
    """분석 결과를 한국어 자연어 요약으로 변환"""
    parts = []
    parts.append(f"오늘의 종합 피로도 점수는 {score}점({level})입니다.")

    if sleep == "POOR":
        hours = sleep_min // 60
        mins = sleep_min % 60
        parts.append(f"수면 시간이 {hours}시간 {mins}분으로 권장 수면 시간(7시간)에 미달합니다.")
    elif sleep == "GOOD":
        parts.append("수면 패턴은 양호한 상태입니다.")

    if activity == "POOR":
        parts.append(f"활동 소모 칼로리가 {calories}kcal로 매우 부족합니다.")
    elif activity == "GOOD":
        parts.append(f"활동량({calories}kcal)은 적정 수준입니다.")

    if heart == "ABNORMAL":
        parts.append(f"안정 시 심박수({hr}bpm)가 정상 범위를 벗어났습니다.")

    return " ".join(parts)


def _generate_recommendation(sleep, activity, heart, body, score):
    """분석 결과에 기반한 맞춤형 추천 조언 생성"""
    recs = []

    if sleep == "POOR":
        recs.append("오늘은 일찍 취침하여 7시간 이상 수면을 취하세요.")
    if activity == "POOR":
        recs.append("가벼운 산책(30분)이나 스트레칭으로 신체 활동량을 높여보세요.")
    if heart == "ABNORMAL":
        recs.append("심박수가 불안정합니다. 카페인 섭취를 줄이고 충분한 휴식을 취하세요.")
    if body == "POOR":
        recs.append("체지방 관리를 위해 유산소 운동과 식단 조절을 병행해보세요.")

    if score >= 80:
        recs.append("⚠️ 피로도가 매우 높습니다. 무리한 활동을 자제하고 충분히 쉬어주세요.")
    elif score >= 60:
        recs.append("피로가 누적되고 있습니다. 가벼운 회복 운동을 추천합니다.")

    if not recs:
        recs.append("현재 컨디션이 양호합니다! 꾸준한 건강 관리를 유지해주세요. 💪")

    return " ".join(recs)
