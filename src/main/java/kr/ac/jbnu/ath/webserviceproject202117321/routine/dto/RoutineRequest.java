package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.ScheduleType;

/**
 * 루틴 등록·수정 요청 (design.md 9장, 12/8 개편 12-4).
 * 한 칸짜리 규칙은 여기 어노테이션이 검사하고, 사이클·일차·할 일 규칙은 RoutineDraft.from()이 검사한다.
 * 이름이 곧 목표라서 목표 칸이 없고, 하루 시간은 할 일 시간으로 서버가 계산하므로 받지 않는다.
 */
public record RoutineRequest(

        @NotBlank(message = "루틴 이름을 적어 주세요.")
        @Size(max = 40, message = "루틴 이름은 40자 이하여야 합니다.")
        String title,

        @Size(max = 200, message = "설명·꿀팁은 200자 이하여야 합니다.")
        String description,

        @NotNull(message = "분야를 골라 주세요.")
        Category category,

        @NotNull(message = "기간을 일수로 정할지 요일로 정할지 골라 주세요.")
        ScheduleType scheduleType,

        @NotNull(message = "기간을 정해 주세요.")
        @Min(value = 1, message = "기간은 1~365일이어야 합니다.")
        @Max(value = 365, message = "기간은 1~365일이어야 합니다.")
        Integer durationDays,

        @NotNull(message = "사이클 길이를 정해 주세요.")
        @Min(value = 1, message = "사이클은 1~31일이어야 합니다.")
        @Max(value = 31, message = "사이클은 1~31일이어야 합니다.")
        Integer cycleDays,

        @NotNull(message = "일차별 할 일을 넣어 주세요.")
        @Size(max = 365, message = "일차는 365개까지 넣을 수 있습니다.")
        List<DayRequest> days
) {
}
