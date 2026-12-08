package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.util.List;

/** 사용자별 페이지: 그 사람(닉네임·칭호·검증 여부) + 작성자 기록 + 공개 루틴 목록 */
public record UserRoutinesResponse(OwnerResponse user, AuthorRecordResponse record,
                                   List<RoutineSummaryResponse> routines) {
}
