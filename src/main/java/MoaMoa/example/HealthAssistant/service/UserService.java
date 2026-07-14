package MoaMoa.example.HealthAssistant.service;

import MoaMoa.example.HealthAssistant.dto.UserCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.UserResponseDto;
import MoaMoa.example.HealthAssistant.dto.UserUpdateRequestDto;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;

    public List<UserResponseDto> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::toResponseDto)
                .toList();
    }

    public UserResponseDto getUserById(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
        return toResponseDto(user);
    }

    @Transactional
    public UserResponseDto createUser(UserCreateRequestDto dto) {
        User user = User.builder()
                .email(dto.getEmail())
                .password(dto.getPassword()) // TODO: 추후 BCrypt 암호화 적용
                .nickname(dto.getNickname())
                .birthDate(dto.getBirthDate())
                .height(dto.getHeight())
                .weight(dto.getWeight())
                .healthGoal(dto.getHealthGoal())
                .build();

        User savedUser = userRepository.save(user);
        return toResponseDto(savedUser);
    }

    @Transactional
    public UserResponseDto updateUser(UUID userId, UserUpdateRequestDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));

        if (dto.getNickname() != null) user.setNickname(dto.getNickname());
        if (dto.getBirthDate() != null) user.setBirthDate(dto.getBirthDate());
        if (dto.getHeight() != null) user.setHeight(dto.getHeight());
        if (dto.getWeight() != null) user.setWeight(dto.getWeight());
        if (dto.getHealthGoal() != null) user.setHealthGoal(dto.getHealthGoal());

        return toResponseDto(user);
    }

    @Transactional
    public void deleteUser(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId);
        }
        userRepository.deleteById(userId);
    }

    private UserResponseDto toResponseDto(User user) {
        return UserResponseDto.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .nickname(user.getNickname())
                .birthDate(user.getBirthDate())
                .gender(user.getGender())
                .height(user.getHeight())
                .weight(user.getWeight())
                .healthGoal(user.getHealthGoal())
                .status(user.getStatus())
                .phone(user.getPhone())
                .createdAt(user.getCreatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .lastLoginIp(user.getLastLoginIp())
                .build();
    }
}
