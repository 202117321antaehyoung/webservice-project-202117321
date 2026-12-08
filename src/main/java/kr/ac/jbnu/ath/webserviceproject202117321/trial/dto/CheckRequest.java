package kr.ac.jbnu.ath.webserviceproject202117321.trial.dto;

import jakarta.validation.constraints.NotNull;

/** 할 일 체크·해제 요청 {checked: true 또는 false} */
public record CheckRequest(
        @NotNull(message = "체크 여부(checked)를 보내 주세요.")
        Boolean checked
) {
}
