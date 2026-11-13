package MoaMoa.example.HealthAssistant.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;

import java.time.Duration;

@Configuration
public class AwsConfig {

    /**
     * Cognito 장애/지연 시 가입·관리자 생성 API가 스레드 풀 전체를 고갈시키지 않도록
     * 짧은 API 호출 타임아웃(전체 3초, 단일 시도 2초)을 적용한다.
     */
    @Bean
    public CognitoIdentityProviderClient cognitoIdentityProviderClient() {
        ClientOverrideConfiguration overrideConfig = ClientOverrideConfiguration.builder()
                .apiCallTimeout(Duration.ofSeconds(3))
                .apiCallAttemptTimeout(Duration.ofSeconds(2))
                .build();

        return CognitoIdentityProviderClient.builder()
                .region(Region.AP_NORTHEAST_2)
                .overrideConfiguration(overrideConfig)
                .build();
    }
}