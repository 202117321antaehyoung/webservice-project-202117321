package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;

/**
 * 루틴 등록·수정 요청 (design.md 9장).
 * 한 칸짜리 규칙은 여기 어노테이션이 검사하고, 일차·할 일 규칙은 RoutineDraft.from()이 검사한다.
 */
public record RoutineRequest(

        @NotBlank(message = "제목을 입력해 주세요.")
        @Size(max = 40, message = "제목은 40자 이하여야 합니다.")
        String title,

        @Size(max = 200, message = "설명은 200자 이하여야 합니다.")
        String description,

        @NotBlank(message = "한 줄 목표를 입력해 주세요.")
        @Size(max = 60, message = "한 줄 목표는 60자 이하여야 합니다.")
        String goal,

        @NotNull(message = "분야를 골라 주세요.")
        Category category,

        @NotNull(message = "기간을 입력해 주세요.")
        @Min(value = 1, message = "기간은 1~365일이어야 합니다.")
        @Max(value = 365, message = "기간은 1~365일이어야 합니다.")
        Integer durationDays,

        @NotNull(message = "하루 예상 시간을 입력해 주세요.")
        @Min(value = 5, message = "하루 예상 시간은 5분~1440분(24시간)이어야 합니다.")
        @Max(value = 1440, message = "하루 예상 시간은 5분~1440분(24시간)이어야 합니다.")
        Integer dailyMinutes,

        @NotNull(message = "일차별 할 일을 넣어 주세요.")
        @Size(max = 365, message = "일차는 365개까지 넣을 수 있습니다.")
        List<DayRequest> days
) {
}
