package kr.ac.jbnu.ath.webserviceproject202117321.common.config;

import java.util.List;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthInterceptor;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.LoginUserArgumentResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    /** 모든 API 요청은 컨트롤러에 닿기 전에 인터셉터가 인증·역할을 먼저 검사한다. 화면 파일(html, js, css)은 검사하지 않는다. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor).addPathPatterns("/api/**");
    }

    /** 컨트롤러 매개변수에 @LoginUser AuthUser 를 쓰면 인터셉터가 확인한 로그인 사용자가 들어간다. */
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new LoginUserArgumentResolver());
    }
}
