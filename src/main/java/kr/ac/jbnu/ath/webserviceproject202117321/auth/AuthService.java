package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.LoginRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.LoginResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.SignupRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.UserResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.jwt.IssuedToken;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.jwt.JwtProvider;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    /** BCrypt는 비밀번호 앞 72바이트만 쓰고, 이를 넘으면 예외를 던진다. 한글은 한 글자가 3바이트라 따로 검사한다 */
    static final int PASSWORD_MAX_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final StatsService statsService;
    private final Clock clock;

    /** 없는 이메일로 로그인할 때도 해시 비교를 한 번 해서, 응답 시간 차이로 가입 여부가 드러나지 않게 한다 */
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtProvider jwtProvider, StatsService statsService, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.statsService = statsService;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * 회원가입. 입력 형식은 SignupRequest의 검증 규칙이 먼저 확인한다.
     * 중복은 여기서 먼저 검사하고, 동시에 들어온 요청은 DB 유니크 제약(uk_users_email, uk_users_nickname)이 막는다.
     */
    @Transactional
    public UserResponse signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        String nickname = request.nickname().strip();

        if (exceedsBcryptLimit(request.password())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "비밀번호가 너무 깁니다. 한글은 한 글자가 3바이트로 계산되어 72바이트를 넘을 수 없습니다.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(ErrorCode.DUPLICATE, "이미 가입된 이메일입니다.");
        }
        if (userRepository.existsByNicknameIgnoreCase(nickname)) {
            throw new ApiException(ErrorCode.DUPLICATE, "이미 사용 중인 닉네임입니다.");
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User user = userRepository.save(User.signUp(email, passwordHash, nickname, LocalDateTime.now(clock)));
        return UserResponse.of(user, null); // 막 가입한 사람은 도전 기록이 없어서 칭호도 없다
    }

    /** 로그인. 이메일이 없는 경우와 비밀번호가 틀린 경우를 같은 응답으로 돌려준다 (어느 쪽이 틀렸는지 알려 주지 않음) */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        Optional<User> found = userRepository.findByEmail(normalizeEmail(request.email()));
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        // BCrypt는 비교할 때 앞 72바이트만 본다. 그대로 비교하면 72바이트짜리 비밀번호 뒤에 아무 글자나 붙여도 로그인된다.
        // 72바이트가 넘는 비밀번호로는 가입할 수 없으므로, 그런 입력은 비교하지 않고 항상 실패로 처리한다
        boolean passwordMatches = !exceedsBcryptLimit(request.password())
                && passwordEncoder.matches(request.password(), hash);
        if (found.isEmpty() || !passwordMatches) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }

        User user = found.get();
        IssuedToken token = jwtProvider.issue(user.getId());
        return new LoginResponse(token.value(), "Bearer", token.expiresInSeconds(),
                UserResponse.of(user, statsService.titleOf(user.getId())));
    }

    /** 내 정보. 인터셉터가 이미 확인한 사용자지만, 이메일 등 최신 값을 DB에서 다시 읽는다 */
    @Transactional(readOnly = true)
    public UserResponse me(AuthUser authUser) {
        return userRepository.findById(authUser.id())
                .map(user -> UserResponse.of(user, statsService.titleOf(user.getId())))
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_TOKEN, "계정을 찾을 수 없습니다. 다시 로그인해 주세요."));
    }

    /** BCrypt가 실제로 쓰는 길이(72바이트)를 넘는지. 한글은 한 글자가 3바이트라 글자 수가 아니라 바이트로 센다 */
    static boolean exceedsBcryptLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES;
    }

    /** 앞뒤 공백 제거 + 소문자. "Tae@Mail.com"과 "tae@mail.com"을 같은 이메일로 본다 */
    static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
