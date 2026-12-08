package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Routine;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.DayPlan;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.PlanItem;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineStatus;

/**
 * 루틴 상세: 요약 + 설명 + 일차별 할 일.
 * hiddenReason은 작성자에게만 채워서 보낸다 (다른 사람은 숨긴 루틴을 볼 수 없음).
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
        RoutineStatus status,
        String hiddenReason,
        boolean mine,
        OwnerResponse owner,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<DayResponse> days
) {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    /** 일차 하나. 쉬는 날이면 rest = true, items는 빈 목록 */
    public record DayResponse(int dayNo, boolean rest, List<ItemResponse> items) {
    }

    /** 할 일 하나. 시각이 없으면 startTime = null */
    public record ItemResponse(String startTime, String content) {
    }

    public static RoutineDetailResponse of(Routine routine, List<DayPlan> days, boolean mine) {
        List<DayResponse> dayResponses = days.stream()
                .map(day -> new DayResponse(day.dayNo(), day.rest(),
                        day.items().stream().map(RoutineDetailResponse::toItem).toList()))
                .toList();
        int restDays = (int) days.stream().filter(DayPlan::rest).count();

        return new RoutineDetailResponse(routine.getId(), routine.getTitle(), routine.getDescription(),
                routine.getGoal(), routine.getCategory(), routine.getCategory().label(),
                routine.getDurationDays(), restDays, routine.getDailyMinutes(), routine.getHeartCount(),
                routine.getStatus(), mine ? routine.getHiddenReason() : null, mine,
                OwnerResponse.from(routine.getOwner()), routine.getCreatedAt(), routine.getUpdatedAt(),
                dayResponses);
    }

    private static ItemResponse toItem(PlanItem item) {
        String time = item.startTime() == null ? null : item.startTime().format(HH_MM);
        return new ItemResponse(time, item.content());
    }
}
