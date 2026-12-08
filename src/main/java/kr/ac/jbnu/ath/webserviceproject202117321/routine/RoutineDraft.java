package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.DayRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.ItemRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineRequest;

/**
 * 규칙 검사를 통과한 루틴 내용 (등록·수정 공통).
 *
 * <p>제목 길이 같은 한 칸짜리 규칙은 RoutineRequest의 어노테이션이 먼저 검사한다.
 * 여기서는 "몇 일차의 몇 번째 할 일"처럼 위치를 알려 줘야 하는 규칙을 검사한다 (design.md 6장 "루틴 등록").
 */
public record RoutineDraft(
        String title,
        String description,
        String goal,
        Category category,
        int durationDays,
        int dailyMinutes,
        List<DayPlan> days
) {

    public static final int MAX_DAYS = 365;
    public static final int MAX_ITEMS_PER_DAY = 15;
    public static final int MAX_CONTENT_LENGTH = 60;

    /** "07:30"처럼 24시간 시:분 */
    private static final Pattern TIME_PATTERN = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");

    /** 일차 하나. 할 일이 없으면 쉬는 날 */
    public record DayPlan(int dayNo, List<PlanItem> items) {
        public boolean rest() {
            return items.isEmpty();
        }
    }

    /** 할 일 하나. position은 그 일차 안에서의 순서(1부터) */
    public record PlanItem(int position, LocalTime startTime, String content) {
    }

    /** 요청을 검사하고, 앞뒤 공백을 지운 값으로 바꾼다. 규칙을 어기면 400과 함께 어느 일차가 틀렸는지 알려 준다 */
    public static RoutineDraft from(RoutineRequest request) {
        int durationDays = request.durationDays();
        List<DayRequest> dayRequests = request.days();

        // 일차 수 = 기간 (작성 화면이 구간 반복으로 채운 결과를 일차별로 그대로 보낸다)
        if (dayRequests.size() != durationDays) {
            throw invalid("일차 수(" + dayRequests.size() + "개)가 기간(" + durationDays + "일)과 같아야 합니다.");
        }

        List<DayPlan> days = new ArrayList<>(durationDays);
        for (int i = 0; i < durationDays; i++) {
            int dayNo = i + 1;
            days.add(toDayPlan(dayNo, dayRequests.get(i)));
        }

        // 1일차와 마지막 일차는 쉬는 날이 될 수 없다 (시작하자마자 쉬거나, 쉬는 날로 끝나는 루틴 방지)
        if (days.getFirst().rest() || days.getLast().rest()) {
            throw invalid("1일차와 마지막 일차는 쉬는 날로 정할 수 없습니다.");
        }

        String description = request.description() == null ? "" : request.description().strip();
        return new RoutineDraft(request.title().strip(), description, request.goal().strip(),
                request.category(), durationDays, request.dailyMinutes(), List.copyOf(days));
    }

    private static DayPlan toDayPlan(int dayNo, DayRequest day) {
        if (day == null) {
            throw invalid(dayNo + "일차 정보가 비어 있습니다.");
        }
        boolean rest = Boolean.TRUE.equals(day.rest());
        List<ItemRequest> itemRequests = day.items() == null ? List.of() : day.items();

        if (rest) {
            if (!itemRequests.isEmpty()) {
                throw invalid(dayNo + "일차: 쉬는 날에는 할 일을 넣을 수 없습니다.");
            }
            return new DayPlan(dayNo, List.of());
        }
        if (itemRequests.isEmpty()) {
            throw invalid(dayNo + "일차: 할 일을 1개 이상 넣거나 쉬는 날로 정해 주세요.");
        }
        if (itemRequests.size() > MAX_ITEMS_PER_DAY) {
            throw invalid(dayNo + "일차: 할 일은 하루 " + MAX_ITEMS_PER_DAY + "개까지 넣을 수 있습니다.");
        }

        List<PlanItem> items = new ArrayList<>(itemRequests.size());
        for (int j = 0; j < itemRequests.size(); j++) {
            int position = j + 1;
            items.add(toPlanItem(dayNo, position, itemRequests.get(j)));
        }
        return new DayPlan(dayNo, List.copyOf(items));
    }

    private static PlanItem toPlanItem(int dayNo, int position, ItemRequest item) {
        String where = dayNo + "일차 " + position + "번째 할 일: ";
        String content = item == null || item.content() == null ? "" : item.content().strip();
        if (content.isEmpty() || content.length() > MAX_CONTENT_LENGTH) {
            throw invalid(where + "내용을 1~" + MAX_CONTENT_LENGTH + "자로 써 주세요.");
        }

        // 시각은 선택. 비어 있으면 시각 없는 할 일
        String time = item.startTime() == null ? "" : item.startTime().strip();
        LocalTime startTime = null;
        if (!time.isEmpty()) {
            if (!TIME_PATTERN.matcher(time).matches()) {
                throw invalid(where + "시각은 07:30처럼 시:분(24시간)으로 써 주세요.");
            }
            startTime = LocalTime.parse(time);
        }
        return new PlanItem(position, startTime, content);
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
