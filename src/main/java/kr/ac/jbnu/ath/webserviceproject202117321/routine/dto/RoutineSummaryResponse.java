package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.time.LocalDateTime;

import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Routine;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.ScheduleType;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.RoutineStats;

/**
 * 목록에 나오는 루틴 한 줄 (일차별 할 일은 빼고 요약 + 통계).
 * scheduleType은 카드의 "4주"·"28일" 표시와 교환 신청 화면의 월요일 시작 안내에 쓴다
 */
public record RoutineSummaryResponse(
        Long id,
        String title,
        Category category,
        String categoryLabel,
        ScheduleType scheduleType,
        int durationDays,
        Integer dailyMinutes, // 시간을 하나도 안 적은 루틴은 null (12-5)
        int heartCount,
        RoutineStatsResponse stats,
        RoutineStatus status,
        OwnerResponse owner,
        LocalDateTime createdAt
) {

    public static RoutineSummaryResponse of(Routine routine, RoutineStats stats, OwnerResponse owner) {
        return new RoutineSummaryResponse(routine.getId(), routine.getTitle(),
                routine.getCategory(), routine.getCategory().label(), routine.getScheduleType(),
                routine.getDurationDays(), routine.getDailyMinutes(), routine.getHeartCount(),
                RoutineStatsResponse.from(stats), routine.getStatus(), owner, routine.getCreatedAt());
    }
}
