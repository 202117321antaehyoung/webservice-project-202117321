package kr.ac.jbnu.ath.webserviceproject202117321.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 회원가입 요청. 규칙을 어기면 서비스까지 가지 않고 400 VALIDATION_FAILED로 거절된다 */
public record SignupRequest(

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Size(max = 100, message = "이메일은 100자 이하여야 합니다.")
        @Email(regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "이메일 형식이 올바르지 않습니다.")
        String email,

        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 64, message = "비밀번호는 8~64자여야 합니다.")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9]).*$", message = "비밀번호에는 영문과 숫자가 각각 1개 이상 들어가야 합니다.")
        String password,

        @NotBlank(message = "닉네임을 입력해 주세요.")
        @Pattern(regexp = "^[가-힣A-Za-z0-9_]{2,12}$", message = "닉네임은 2~12자의 한글·영문·숫자·밑줄(_)만 쓸 수 있습니다.")
        String nickname
) {
}
