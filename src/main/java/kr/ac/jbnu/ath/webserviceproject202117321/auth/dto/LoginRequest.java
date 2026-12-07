package kr.ac.jbnu.ath.webserviceproject202117321.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 로그인 요청. 형식 규칙은 확인하지 않고, 가입 정보와 맞는지만 본다 */
public record LoginRequest(

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Size(max = 100, message = "이메일은 100자 이하여야 합니다.")
        String email,

        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Size(max = 100, message = "비밀번호가 너무 깁니다.")
        String password
) {
}
