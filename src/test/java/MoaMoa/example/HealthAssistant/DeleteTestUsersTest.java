package MoaMoa.example.HealthAssistant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
public class DeleteTestUsersTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    public void deleteUsers() {
        int deleted = jdbcTemplate.update("DELETE FROM users WHERE email IN ('finalfinal@test.com', 'cogtest', '최종보스', '트레일', '마지막', '리얼테스트', '파이널파이널파이널') OR nickname IN ('finalfinal@test.com', 'cogtest', '최종보스', '트레일', '마지막', '리얼테스트', '파이널파이널파이널')");
        System.out.println("Deleted " + deleted + " test users.");
    }
}
