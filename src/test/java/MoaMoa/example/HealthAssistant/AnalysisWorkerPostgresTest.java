package MoaMoa.example.HealthAssistant;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Opt-in only: runs destructive create/drop tests against a disposable local database. */
@EnabledIfEnvironmentVariable(named = "OUTBOX_PG_TEST", matches = "true")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AnalysisWorkerPostgresTest extends AnalysisWorkerIntegrationTest {
    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry properties) {
        String port = System.getenv("OUTBOX_PG_PORT");
        if (port == null || !port.matches("[0-9]{1,5}")) {
            throw new IllegalArgumentException("OUTBOX_PG_PORT must be the disposable local container port");
        }
        properties.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:" + port + "/outbox_test");
        properties.add("spring.datasource.username", () -> "outbox_test");
        properties.add("spring.datasource.password", () -> "outbox_local_test_only");
        properties.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        properties.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        properties.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
    }
}
