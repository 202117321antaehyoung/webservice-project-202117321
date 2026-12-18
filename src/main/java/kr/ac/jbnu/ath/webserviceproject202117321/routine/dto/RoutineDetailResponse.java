package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.time.LocalDateTime;
import java.util.List;

import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Routine;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.DayPlan;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.PlanItem;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.ScheduleType;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.DayStat;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.RoutineStats;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.dto.DayStatResponse;

/**
 * 루틴 상세: 요약 + 설명 + 일차별 할 일 + 통계(일차별 달성률·고비 일차 포함).
 * hiddenReason은 작성자에게만 채워서 보낸다 (다른 사람은 숨긴 루틴을 볼 수 없음).
 *
 * @param scheduleType 기간 방식 (DAYS 일수 / WEEK 요일, 12-4)
 * @param cycleDays    사이클 길이(일). 작성 화면이 다시 고칠 때 사이클을 되살린다
 * @param dailyMinutes 하루 시간(분): 할 일이 있는 날의 하루 합(적어 둔 시간만) 평균(올림). 시간을 하나도 안 적었으면 null (12-5)
 * @param hasTrials    작성자에게만: 다른 사람의 도전 기록이 있어서 분야·기간·기간 방식을 바꿀 수 없는지 (작성 화면이 그 칸을 잠근다).
 *                     작성자 자신의 도전(내 루틴 하기)은 세지 않는다 (12-5).
 *                     다른 사람에게는 항상 false
 * @param dayStats     할 일이 있는 일차마다 달성률 (쉬는 날은 없음, 맞은 사람이 없으면 0명)
 * @param hardestDay   고비 일차: %로 보여 주는 일차 중 가장 낮은 일차 (같으면 앞 일차). 없으면 null
 */
public record RoutineDetailResponse(
        Long id,
        String title,
        String description,
        Category category,
        String categoryLabel,
        ScheduleType scheduleType,
        int durationDays,
        int cycleDays,
        int restDays,
        Integer dailyMinutes,
        int heartCount,
        RoutineStatsResponse stats,
        RoutineStatus status,
        String hiddenReason,
        boolean mine,
        boolean hasTrials,
        OwnerResponse owner,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<DayResponse> days,
        List<DayStatResponse> dayStats,
        DayStatResponse hardestDay
) {

    /** 일차 하나. 쉬는 날이면 rest = true, items는 빈 목록 */
    public record DayResponse(int dayNo, boolean rest, List<ItemResponse> items) {
    }

    /** 할 일 하나: 무엇을, 얼마나(분). 12/8 전에 만든 할 일은 minutes = null */
    public record ItemResponse(String content, Integer minutes) {
    }

    /**
     * @param dayStats 할 일이 있는 일차의 달성률 (일차 순)
     */
    public static RoutineDetailResponse of(Routine routine, List<DayPlan> days, boolean mine, boolean hasTrials,
                                           RoutineStats stats, OwnerResponse owner, List<DayStat> dayStats) {
        List<DayResponse> dayResponses = days.stream()
                .map(day -> new DayResponse(day.dayNo(), day.rest(),
                        day.items().stream().map(RoutineDetailResponse::toItem).toList()))
                .toList();
        int restDays = (int) days.stream().filter(DayPlan::rest).count();
        DayStatResponse hardest = StatsService.hardestDay(dayStats).map(DayStatResponse::from).orElse(null);

        return new RoutineDetailResponse(routine.getId(), routine.getTitle(), routine.getDescription(),
                routine.getCategory(), routine.getCategory().label(), routine.getScheduleType(),
                routine.getDurationDays(), routine.getCycleDays(), restDays, routine.getDailyMinutes(),
                routine.getHeartCount(), RoutineStatsResponse.from(stats), routine.getStatus(),
                mine ? routine.getHiddenReason() : null, mine, mine && hasTrials, owner, routine.getCreatedAt(),
                routine.getUpdatedAt(),
                dayResponses, dayStats.stream().map(DayStatResponse::from).toList(), hardest);
    }

    private static ItemResponse toItem(PlanItem item) {
        return new ItemResponse(item.content(), item.minutes());
    }
}
