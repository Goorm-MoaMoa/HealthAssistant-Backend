# 최신 main 통합 및 배포 준비 검증

- 기준: `feat/analysis-outbox`에 main `ad4a48c` 반영, Outbox 작업 복원. Git 충돌 없음. 백업 stash 유지.
- `/api/coaching/admin/**`에 기존 관리자 경로와 동일한 역할 검사 적용. 비로그인 401, 일반 사용자 403, 관리자 역할 4종 허용.
- 격리된 PostgreSQL 16을 사용한 Outbox 통합 16개, 설정·스케줄러 3개, 분석 API 3개, 관리자 권한 6개: 총 28개 통과. 운영 RDS는 PostgreSQL 18.3이며 이번 테스트는 운영 DB에서 실행하지 않음.
- clean 빌드 후 bootJar 생성 성공. `linux/amd64` Docker 이미지 `healthassistant-backend:outbox-local-20260919` 빌드 성공.
- 로컬 검증 명령(전용 임시 DB 환경변수 설정 필요):

```powershell
.\gradlew.bat clean test --tests '*OutboxPublisherPostgresTest' --tests '*OutboxPublisherConfigTest' --tests '*AnalysisJobApiTest' --tests '*CoachingAdminSecurityTest' bootJar --no-daemon
docker build --platform linux/amd64 -t healthassistant-backend:outbox-local-20260919 .
```

## 남은 작업

이번 검증은 전체 애플리케이션의 운영 환경 기동이나 실제 SQS 전송 검증을 포함하지 않는다. SQS 전송 테스트에는 모의 클라이언트를 사용했다. 커밋·푸시·ECR 업로드·ECS 배포는 수행하지 않았다.

ECS 개정 6에 준비한 Task Role과 Outbox 환경변수를 새 이미지와 함께 적용해야 한다. 현재 서비스는 개정 5를 사용하며, 기존 CodePipeline ECS 배포는 서비스가 사용 중인 개정을 기준으로 한다. main 반영 전에 자동 배포 순서를 조율해야 한다.
