package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.util.List;

/** 목록 한 쪽 (20개씩). hasNext가 true면 page + 1로 다음 쪽을 부른다 */
public record RoutinePageResponse(List<RoutineSummaryResponse> items, int page, boolean hasNext) {
}
