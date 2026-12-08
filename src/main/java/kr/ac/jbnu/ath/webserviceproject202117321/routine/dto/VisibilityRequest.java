package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import jakarta.validation.constraints.NotNull;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineStatus;

/** 공개·비공개 전환 요청. PUBLIC 또는 PRIVATE만 받는다 (서비스에서 검사) */
public record VisibilityRequest(
        @NotNull(message = "공개 여부를 골라 주세요.")
        RoutineStatus visibility
) {
}
