package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import java.lang.annotation.Annotation;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.jwt.JwtProvider;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 모든 /api/** 요청이 컨트롤러에 닿기 전에 거치는 문.
 * 안내문의 서버 검사 순서 중 "1) 인증 → 2) 권한(역할)"을 여기서 하고,
 * "3) 상태·조건 → 4) 저장"은 각 서비스가 한다. 화면에서 버튼을 숨겨도 이 검사는 항상 한다.
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    /** 확인한 로그인 사용자를 요청에 담아 둘 때 쓰는 이름 (LoginUserArgumentResolver가 꺼내 씀) */
    public static final String AUTH_USER = AuthInterceptor.class.getName() + ".AUTH_USER";

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtProvider jwtProvider;
    private final UserRepository userRepository;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true; // 컨트롤러 메서드가 아닌 요청(없는 주소 등)은 그대로 넘겨 404로 처리
        }
        boolean publicApi = has(method, PublicApi.class);
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        // 1) 인증: 토큰이 없으면 공개 API만 통과
        if (header == null || header.isBlank()) {
            if (publicApi) {
                return true;
            }
            throw new ApiException(ErrorCode.TOKEN_REQUIRED);
        }

        AuthUser user;
        try {
            user = authenticate(header);
        } catch (ApiException e) {
            if (publicApi) {
                return true; // 공개 API는 만료·잘못된 토큰이어도 비로그인으로 보여 준다
            }
            throw e;
        }
        request.setAttribute(AUTH_USER, user);

        // 2) 권한: 관리자 API는 DB에서 방금 확인한 역할로 판단
        if (has(method, AdminOnly.class) && !user.isAdmin()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "관리자만 사용할 수 있는 기능입니다.");
        }
        return true;
    }

    /** "Bearer 토큰" 헤더를 검사하고, 토큰 속 사용자가 DB에 실제로 있는지까지 확인한다 */
    private AuthUser authenticate(String header) {
        if (!header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            throw new ApiException(ErrorCode.INVALID_TOKEN);
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        long userId = jwtProvider.parseUserId(token);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_TOKEN, "계정을 찾을 수 없습니다. 다시 로그인해 주세요."));
        return new AuthUser(user.getId(), user.getNickname(), user.getRole());
    }

    private static boolean has(HandlerMethod method, Class<? extends Annotation> annotation) {
        return method.hasMethodAnnotation(annotation) || method.getBeanType().isAnnotationPresent(annotation);
    }
}
