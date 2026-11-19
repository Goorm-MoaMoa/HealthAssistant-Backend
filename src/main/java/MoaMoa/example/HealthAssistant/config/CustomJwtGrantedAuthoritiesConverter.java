package MoaMoa.example.HealthAssistant.config;

import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class CustomJwtGrantedAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private final UserRepository userRepository;

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        String email = jwt.getClaimAsString("email");

        // 1. 이메일이 없으면 빈 권한 반환 (비정상 토큰)
        if (email == null) {
            return java.util.Collections.emptyList();
        }

        // 2. Cognito 사용자 그룹 검사 (cognito:groups 클레임에 'Admin'이 없으면 접근 거부)
        java.util.List<String> cognitoGroups = jwt.getClaimAsStringList("cognito:groups");
        if (cognitoGroups == null || !cognitoGroups.contains("Admin")) {
            return java.util.Collections.emptyList();
        }

        // 3. DB에서 사용자 및 권한 조회 (활성 상태인 계정만 권한 부여)
        return userRepository.findByEmail(email)
                .filter(user -> user.getStatus() == null || "ACTIVE".equalsIgnoreCase(user.getStatus()))
                .map(User::getRoles)
                .orElse(java.util.Collections.emptySet())
                .stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .collect(Collectors.toList());
    }
}
