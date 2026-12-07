package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import jakarta.validation.Valid;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.LoginRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.LoginResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.SignupRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 회원가입·로그인·내 정보 API (design.md 9장 "인증") */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PublicApi
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse signup(@Valid @RequestBody SignupRequest request) {
        return authService.signup(request);
    }

    @PublicApi
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /** @PublicApi가 없으므로 인터셉터가 토큰을 먼저 검사한다 */
    @GetMapping("/me")
    public UserResponse me(@LoginUser AuthUser user) {
        return authService.me(user);
    }
}
