package MoaMoa.example.HealthAssistant.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;

/**
 * Firebase Admin SDK 초기화 설정
 * firebase-service-account.json 파일을 로드하여 FCM 푸시 알림 발송을 가능하게 합니다.
 *
 * 설정 파일 위치: src/main/resources/firebase-service-account.json
 * ※ 이 파일은 Firebase Console > 프로젝트 설정 > 서비스 계정 > 새 비공개 키 생성 으로 다운로드 가능
 */
@Slf4j
@Configuration
public class FirebaseConfig {

    @Value("${FIREBASE_CREDENTIALS:}")
    private String firebaseCredentialsJson;

    @PostConstruct
    public void initialize() {
        if (FirebaseApp.getApps().isEmpty()) {
            try {
                java.io.InputStream serviceAccount = null;

                // 1. 환경 변수 (AWS SSM Parameter Store) 주입 확인
                if (firebaseCredentialsJson != null && !firebaseCredentialsJson.isBlank()) {
                    log.info("🔐 환경변수(SSM Parameter)로부터 Firebase 인증 키 로드");
                    serviceAccount = new java.io.ByteArrayInputStream(firebaseCredentialsJson.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                } else {
                    // 2. 외부 파일 경로 확인
                    java.io.File externalFile = new java.io.File("/home/ubuntu/app/firebase-service-account.json");
                    if (externalFile.exists()) {
                        log.info("📁 외부 경로 Firebase 키 파일 로드: {}", externalFile.getAbsolutePath());
                        serviceAccount = new java.io.FileInputStream(externalFile);
                    } else {
                        // 3. ClassPath 리소스 파일 확인
                        ClassPathResource resource = new ClassPathResource("firebase-service-account.json");
                        if (resource.exists()) {
                            log.info("📁 ClassPath 경로 Firebase 키 파일 로드");
                            serviceAccount = resource.getInputStream();
                        }
                    }
                }

                if (serviceAccount == null) {
                    log.warn("⚠️ firebase-service-account.json 파일이 없습니다. FCM 푸시 알림이 비활성화됩니다.");
                    log.warn("   Firebase Console에서 서비스 계정 키를 발급받아 src/main/resources/ 에 추가해주세요.");
                    return;
                }

                FirebaseOptions options = FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                        .build();

                FirebaseApp.initializeApp(options);
                log.info("✅ Firebase Admin SDK 초기화 완료 — FCM 푸시 알림 활성화");
            } catch (IOException e) {
                log.error("❌ Firebase 초기화 실패: {}", e.getMessage());
            }
        }
    }
}
