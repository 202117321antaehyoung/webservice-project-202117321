package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Routine;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.DayPlan;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.PlanItem;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.DayStat;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.RoutineStats;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.dto.DayStatResponse;

/**
 * 루틴 상세: 요약 + 설명 + 일차별 할 일 + 통계(일차별 달성률·고비 일차 포함).
 * hiddenReason은 작성자에게만 채워서 보낸다 (다른 사람은 숨긴 루틴을 볼 수 없음).
 *
 * @param dayStats   할 일이 있는 일차마다 달성률 (쉬는 날은 없음, 맞은 사람이 없으면 0명)
 * @param hardestDay 고비 일차: %로 보여 주는 일차 중 가장 낮은 일차 (같으면 앞 일차). 없으면 null
 */
public record RoutineDetailResponse(
        Long id,
        String title,
        String description,
        String goal,
        Category category,
        String categoryLabel,
        int durationDays,
        int restDays,
        int dailyMinutes,
        int heartCount,
        RoutineStatsResponse stats,
        RoutineStatus status,
        String hiddenReason,
        boolean mine,
        OwnerResponse owner,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<DayResponse> days,
        List<DayStatResponse> dayStats,
        DayStatResponse hardestDay
) {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    /** 일차 하나. 쉬는 날이면 rest = true, items는 빈 목록 */
    public record DayResponse(int dayNo, boolean rest, List<ItemResponse> items) {
    }

    /** 할 일 하나. 시각이 없으면 startTime = null */
    public record ItemResponse(String startTime, String content) {
    }

    /**
     * @param dayStats 할 일이 있는 일차의 달성률 (일차 순)
     */
    public static RoutineDetailResponse of(Routine routine, List<DayPlan> days, boolean mine, RoutineStats stats,
                                           OwnerResponse owner, List<DayStat> dayStats) {
        List<DayResponse> dayResponses = days.stream()
                .map(day -> new DayResponse(day.dayNo(), day.rest(),
                        day.items().stream().map(RoutineDetailResponse::toItem).toList()))
                .toList();
        int restDays = (int) days.stream().filter(DayPlan::rest).count();
        DayStatResponse hardest = StatsService.hardestDay(dayStats).map(DayStatResponse::from).orElse(null);

        return new RoutineDetailResponse(routine.getId(), routine.getTitle(), routine.getDescription(),
                routine.getGoal(), routine.getCategory(), routine.getCategory().label(),
                routine.getDurationDays(), restDays, routine.getDailyMinutes(), routine.getHeartCount(),
                RoutineStatsResponse.from(stats), routine.getStatus(), mine ? routine.getHiddenReason() : null, mine,
                owner, routine.getCreatedAt(), routine.getUpdatedAt(), dayResponses,
                dayStats.stream().map(DayStatResponse::from).toList(), hardest);
    }

    private static ItemResponse toItem(PlanItem item) {
        String time = item.startTime() == null ? null : item.startTime().format(HH_MM);
        return new ItemResponse(time, item.content());
    }
}
