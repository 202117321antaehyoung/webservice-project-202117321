package kr.ac.jbnu.ath.webserviceproject202117321.swap.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/**
 * 친구 교환 신청 {partnerId, myRoutineId, partnerRoutineId, durationDays, startDate}.
 * 상대 번호를 함께 받는 이유: 두 사람의 사용자 행 잠금을 트랜잭션의 첫 SQL로 하려면 루틴을 읽기 전에 상대를 알아야 한다 (design.md 7-2)
 */
public record SwapRequest(
        @NotNull(message = "교환할 친구를 골라 주세요.")
        Long partnerId,

        @NotNull(message = "교환에 내놓을 내 루틴을 골라 주세요.")
        Long myRoutineId,

        @NotNull(message = "해 볼 친구의 루틴을 골라 주세요.")
        Long partnerRoutineId,

        @NotNull(message = "교환 기간(1·3·7일)을 골라 주세요.")
        Integer durationDays,

        @NotNull(message = "시작일을 골라 주세요.")
        LocalDate startDate
) {
}
