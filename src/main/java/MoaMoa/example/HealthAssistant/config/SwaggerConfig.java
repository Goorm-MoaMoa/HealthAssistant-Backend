package MoaMoa.example.HealthAssistant.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI healthAssistantOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("HealthAssistant API")
                        .version("0.1.0")
                        .description("헬스케어 코칭 서비스 백엔드 API 문서\n\n"
                                + "프론트엔드(admin-web, mobile-app)와의 API 통신 스펙을 정의합니다."));
    }
}
