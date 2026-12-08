package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.time.LocalDateTime;

import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Routine;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.RoutineStats;

/** 목록에 나오는 루틴 한 줄 (일차별 할 일은 빼고 요약 + 통계) */
public record RoutineSummaryResponse(
        Long id,
        String title,
        String goal,
        Category category,
        String categoryLabel,
        int durationDays,
        int dailyMinutes,
        int heartCount,
        RoutineStatsResponse stats,
        RoutineStatus status,
        OwnerResponse owner,
        LocalDateTime createdAt
) {

    public static RoutineSummaryResponse of(Routine routine, RoutineStats stats, OwnerResponse owner) {
        return new RoutineSummaryResponse(routine.getId(), routine.getTitle(), routine.getGoal(),
                routine.getCategory(), routine.getCategory().label(), routine.getDurationDays(),
                routine.getDailyMinutes(), routine.getHeartCount(), RoutineStatsResponse.from(stats),
                routine.getStatus(), owner, routine.getCreatedAt());
    }
}
