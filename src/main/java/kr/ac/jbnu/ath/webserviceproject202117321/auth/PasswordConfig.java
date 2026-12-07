package kr.ac.jbnu.ath.webserviceproject202117321.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class PasswordConfig {

    /**
     * 비밀번호는 BCrypt 해시로만 저장한다. 솔트(무작위 값)가 해시 문자열 안에 들어 있어 컬럼 하나로 관리된다.
     * 같은 비밀번호라도 저장할 때마다 다른 해시가 나온다.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
