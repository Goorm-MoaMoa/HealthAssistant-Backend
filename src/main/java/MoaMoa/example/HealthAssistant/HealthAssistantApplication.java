package MoaMoa.example.HealthAssistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@EnableScheduling
@EnableJpaAuditing
@SpringBootApplication
@RestController
public class HealthAssistantApplication {

	public static void main(String[] args) {
		SpringApplication.run(HealthAssistantApplication.class, args);
	}

	@GetMapping("/api/health")
	public String checkHealth() {
		return "통신 완료";
	}
}
