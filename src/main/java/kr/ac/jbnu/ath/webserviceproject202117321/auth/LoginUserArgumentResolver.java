package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** @LoginUser AuthUser 매개변수에 인터셉터가 담아 둔 로그인 사용자를 넣어 준다 */
public class LoginUserArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(LoginUser.class)
                && AuthUser.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Object user = webRequest.getAttribute(AuthInterceptor.AUTH_USER, RequestAttributes.SCOPE_REQUEST);
        LoginUser annotation = parameter.getParameterAnnotation(LoginUser.class);
        if (user == null && annotation != null && annotation.required()) {
            throw new ApiException(ErrorCode.TOKEN_REQUIRED);
        }
        return user;
    }
}
