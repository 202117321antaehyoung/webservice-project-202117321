package kr.ac.jbnu.ath.webserviceproject202117321;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan // @ConfigurationProperties가 붙은 설정 클래스(JwtProperties 등)를 찾아 설정값을 채움
public class WebserviceProject202117321Application {

    public static void main(String[] args) {
        SpringApplication.run(WebserviceProject202117321Application.class, args);
    }

}
