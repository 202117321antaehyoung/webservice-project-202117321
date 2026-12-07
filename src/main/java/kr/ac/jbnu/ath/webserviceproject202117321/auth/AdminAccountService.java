package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import jakarta.validation.Validator;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.SignupRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.user.Role;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 서버 설정(ADMIN_*)으로 관리자 계정을 준비한다. 앱이 시작될 때 AdminAccountInitializer가 부른다.
 *
 * <pre>
 * 상황                         처리
 * ADMIN_EMAIL이 비어 있음       아무것도 하지 않음
 * 그 이메일의 계정이 없음        회원가입과 같은 규칙으로 검사한 뒤 관리자(ADMIN) 계정을 만듦
 * 이미 관리자                   아무것도 하지 않음 (앱을 다시 시작할 때마다 실행되므로)
 * 일반 회원(USER)으로 가입돼 있음 ADMIN_PASSWORD가 그 계정의 비밀번호와 맞을 때만 관리자로 바꿈
 * </pre>
 *
 * 설정이 규칙에 맞지 않으면 예외를 던져 앱 시작을 멈춘다.
 * JWT_SECRET과 같은 방식: 잘못된 설정으로 조용히 운영되는 것보다, 시작하지 않고 로그로 이유를 알리는 편이 안전하다.
 */
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    /** 준비 결과 (시작 로그와 테스트에서 사용) */
    public enum Result {
        NOT_CONFIGURED, CREATED, PROMOTED, ALREADY_ADMIN
    }

    private final UserRepository userRepository;
    private final AuthService authService;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;

    /** 계정 생성과 역할 변경을 한 트랜잭션으로 묶는다 → 중간에 실패하면 계정도 만들어지지 않는다 */
    @Transactional
    public Result prepare(AdminAccountProperties admin) {
        if (!admin.configured()) {
            return Result.NOT_CONFIGURED;
        }
        String email = AuthService.normalizeEmail(admin.email());
        Optional<User> existing = userRepository.findByEmail(email);

        // 1) 계정이 없으면 새로 만든다
        if (existing.isEmpty()) {
            SignupRequest request = new SignupRequest(admin.email(), admin.password(), admin.nickname());
            checkSignupRules(request); // 약한 비밀번호로 관리자 계정이 생기지 않게 회원가입과 같은 형식 규칙 검사
            try {
                authService.signup(request); // 회원가입과 같은 코드: 72바이트·중복 검사, BCrypt 해시 저장 (역할은 USER)
            } catch (ApiException e) {
                throw new IllegalStateException("관리자 계정을 만들 수 없습니다. ADMIN_* 설정을 확인해 주세요: " + e.getMessage());
            }
            userRepository.findByEmail(email).orElseThrow().changeRole(Role.ADMIN); // 같은 트랜잭션 안에서 역할만 ADMIN으로
            return Result.CREATED;
        }

        // 2) 이미 관리자면 그대로 둔다 (재시작할 때마다 이 경우가 된다. 비밀번호도 바꾸지 않음)
        User user = existing.get();
        if (user.getRole() == Role.ADMIN) {
            return Result.ALREADY_ADMIN;
        }

        // 3) 일반 회원으로 가입된 이메일: 그 계정의 비밀번호를 아는 경우에만 관리자로 바꾼다
        //    (누군가 관리자로 쓸 이메일로 먼저 가입해 두는 방법으로 관리자 권한을 가로채지 못하게)
        if (!passwordMatches(admin.password(), user.getPasswordHash())) {
            throw new IllegalStateException("ADMIN_EMAIL(" + email + ")은 이미 일반 회원으로 가입된 계정입니다. "
                    + "이 계정을 관리자로 지정하려면 ADMIN_PASSWORD에 그 계정의 비밀번호를 넣고, "
                    + "아니라면 다른 이메일을 쓰세요.");
        }
        user.changeRole(Role.ADMIN);
        return Result.PROMOTED;
    }

    /** SignupRequest에 붙은 검증 규칙(@NotBlank, @Size, @Pattern 등)을 직접 실행한다. API에서는 @Valid가 하는 일 */
    private void checkSignupRules(SignupRequest request) {
        List<String> problems = validator.validate(request).stream()
                .map(violation -> "ADMIN_" + violation.getPropertyPath().toString().toUpperCase(Locale.ROOT)
                        + ": " + violation.getMessage())
                .sorted()
                .toList();
        if (!problems.isEmpty()) {
            throw new IllegalStateException("관리자 계정 설정이 회원가입 규칙에 맞지 않습니다. " + String.join(" / ", problems));
        }
    }

    /** 로그인과 같은 비교: BCrypt는 앞 72바이트만 비교하므로, 72바이트가 넘는 값은 비교하지 않고 불일치로 본다 */
    private boolean passwordMatches(String rawPassword, String passwordHash) {
        if (rawPassword == null || rawPassword.isEmpty() || AuthService.exceedsBcryptLimit(rawPassword)) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, passwordHash);
    }
}
