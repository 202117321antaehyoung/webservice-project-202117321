package kr.ac.jbnu.ath.webserviceproject202117321.trial.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/** 따라 하기 시작 요청 {routineId, startDate}. 시작일은 "2026-12-07" 형식 */
public record StartTrialRequest(
        @NotNull(message = "따라 할 루틴을 골라 주세요.")
        Long routineId,

        @NotNull(message = "시작일을 골라 주세요.")
        LocalDate startDate
) {
}
