package kr.ac.jbnu.ath.webserviceproject202117321.trial.dto;

import java.util.List;

/**
 * 내 도전 목록.
 *
 * @param activeCount 지금 진행 중(예정 포함)인 도전 수. 화면에 "n/10"으로 보여 준다
 * @param maxActive   동시에 진행할 수 있는 최대 수 (10)
 * @param items       진행 중(오늘 일차가 있는 것) → 예정 → 끝난 것(최근에 끝난 순)
 */
public record MyTrialsResponse(int activeCount, int maxActive, List<TrialSummaryResponse> items) {
}
