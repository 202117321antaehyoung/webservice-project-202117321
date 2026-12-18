package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.util.ArrayList;
import java.util.List;

import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.DayRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.ItemRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineRequest;

/**
 * 규칙 검사를 통과한 루틴 내용 (등록·수정 공통).
 *
 * <p>이름 길이 같은 한 칸짜리 규칙은 RoutineRequest의 어노테이션이 먼저 검사한다.
 * 여기서는 기간 방식·사이클처럼 여러 칸을 함께 봐야 하는 규칙과
 * "몇 일차의 몇 번째 할 일"처럼 위치를 알려 줘야 하는 규칙을 검사한다 (design.md 6장 "루틴 등록", 12-4).
 *
 * <p>사이클은 화면의 입력 도구다. 화면이 사이클을 기간만큼 이어 붙여 일차별로 보내고, 서버는 일차별로 검사·저장한다.
 *
 * @param dailyMinutes 하루 시간 = 할 일이 있는 날마다 할 일 시간을 더한 값의 평균(올림). 입력받지 않고 여기서 계산한다.
 *                     시간을 안 적은 할 일은 0분으로 보고, 하나도 안 적었으면 null (12-5)
 */
public record RoutineDraft(
        String title,
        String description,
        Category category,
        ScheduleType scheduleType,
        int durationDays,
        int cycleDays,
        Integer dailyMinutes,
        List<DayPlan> days
) {

    public static final int MAX_DAYS = 365;
    public static final int MAX_CYCLE_DAYS = 31;
    public static final int MAX_ITEMS_PER_DAY = 15;
    public static final int MAX_CONTENT_LENGTH = 60;
    /** 할 일 하나에 걸리는 시간의 상한 (10시간) */
    public static final int MAX_ITEM_MINUTES = 600;
    /** 하루 = 1440분. 한 일차의 할 일 시간 합은 이보다 길 수 없다 */
    public static final int MINUTES_PER_DAY = 1440;

    /** 일차 하나. 할 일이 없으면 쉬는 날 */
    public record DayPlan(int dayNo, List<PlanItem> items) {
        public boolean rest() {
            return items.isEmpty();
        }

        /** 그날 할 일 시간의 합. 시간을 안 적은 할 일(null)은 0으로 센다 */
        public int totalMinutes() {
            return items.stream().mapToInt(item -> item.minutes() == null ? 0 : item.minutes()).sum();
        }
    }

    /**
     * 할 일 하나. position은 그 일차 안에서의 순서(1부터).
     * minutes는 걸리는 시간(분, 선택). 안 적은 할 일과 12/8 전에 만든 할 일은 null이다
     */
    public record PlanItem(int position, String content, Integer minutes) {
    }

    /** 요청을 검사하고, 앞뒤 공백을 지운 값으로 바꾼다. 규칙을 어기면 400과 함께 무엇이 틀렸는지 알려 준다 */
    public static RoutineDraft from(RoutineRequest request) {
        ScheduleType scheduleType = request.scheduleType();
        int durationDays = request.durationDays();
        int cycleDays = request.cycleDays();

        // ① 기간 방식과 사이클: 사이클은 기간보다 길 수 없다 (10일 루틴에 14일 사이클은 의미가 없음)
        if (cycleDays > durationDays) {
            throw invalid("사이클(" + cycleDays + "일)은 기간(" + durationDays + "일)보다 길 수 없습니다.");
        }
        // 요일 루틴은 월~일 한 주가 한 사이클이고, 기간은 주 단위(7일의 배수)
        if (scheduleType == ScheduleType.WEEK
                && (cycleDays != ScheduleType.WEEK_DAYS || durationDays % ScheduleType.WEEK_DAYS != 0)) {
            throw invalid("요일 루틴은 기간을 주 단위(7일의 배수)로 정하고, 한 주(7일)를 한 사이클로 합니다.");
        }

        // ② 일차 수 = 기간 (화면이 사이클을 이어 붙인 결과를 일차별로 그대로 보낸다)
        List<DayRequest> dayRequests = request.days();
        if (dayRequests.size() != durationDays) {
            throw invalid("일차 수(" + dayRequests.size() + "개)가 기간(" + durationDays + "일)과 같아야 합니다.");
        }

        List<DayPlan> days = new ArrayList<>(durationDays);
        for (int i = 0; i < durationDays; i++) {
            int dayNo = i + 1;
            days.add(toDayPlan(dayNo, dayRequests.get(i)));
        }

        // ③ 1일차는 쉬는 날이 될 수 없다 (시작하자마자 쉬는 루틴 방지).
        //    마지막 일차는 쉬어도 된다: 요일 루틴의 일요일 휴식 (그 도전은 마지막 날짜가 지나면 끝난다, 12-4)
        if (days.getFirst().rest()) {
            throw invalid("1일차는 쉬는 날로 정할 수 없습니다. 첫날에는 할 일을 1개 이상 넣어 주세요.");
        }

        String description = request.description() == null ? "" : request.description().strip();
        return new RoutineDraft(request.title().strip(), description, request.category(), scheduleType,
                durationDays, cycleDays, averageDailyMinutes(days), List.copyOf(days));
    }

    /**
     * 하루 시간 = 할 일이 있는 날들의 "하루 할 일 시간 합"의 평균, 올림.
     * 정수 계산: (합 + 날 수 - 1) / 날 수. 예: 60분·61분 → 121 / 2 = 60.5 → 61분
     * 시간을 적은 할 일이 하나라도 있으면 합이 1분 이상이라 결과는 1~1440분이다 (DB 제약 ck_routines_minutes).
     * 하나도 없으면 하루 시간을 알 수 없으므로 null → 목록의 "하루 시간" 거르기에서 빠진다 (12-5)
     */
    static Integer averageDailyMinutes(List<DayPlan> days) {
        int total = 0;
        int workDays = 0;
        for (DayPlan day : days) {
            if (!day.rest()) {
                total += day.totalMinutes();
                workDays++;
            }
        }
        if (total == 0) {
            return null;
        }
        return (total + workDays - 1) / workDays;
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
        DayPlan plan = new DayPlan(dayNo, List.copyOf(items));

        // 하루 할 일 시간 합은 하루(1440분)를 넘을 수 없다
        if (plan.totalMinutes() > MINUTES_PER_DAY) {
            throw invalid(dayNo + "일차: 할 일 시간을 모두 더하면 " + plan.totalMinutes() + "분이라 하루("
                    + MINUTES_PER_DAY + "분)를 넘습니다. 시간을 줄이거나 할 일을 나눠 주세요.");
        }
        return plan;
    }

    private static PlanItem toPlanItem(int dayNo, int position, ItemRequest item) {
        String where = dayNo + "일차 " + position + "번째 할 일: ";
        String content = item == null || item.content() == null ? "" : item.content().strip();
        if (content.isEmpty() || content.length() > MAX_CONTENT_LENGTH) {
            throw invalid(where + "내용을 1~" + MAX_CONTENT_LENGTH + "자로 써 주세요.");
        }
        // 걸리는 시간은 선택 (12-5): 비워 두면 null. 적었다면 1~600분
        //   (몇 시에 할지는 사람마다 달라서 받지 않고, 얼마나 걸리는지만 받는다)
        Integer minutes = item.minutes();
        if (minutes != null && (minutes < 1 || minutes > MAX_ITEM_MINUTES)) {
            throw invalid(where + "걸리는 시간은 1~" + MAX_ITEM_MINUTES + "분으로 적어 주세요. (모르면 비워 둬도 돼요)");
        }
        return new PlanItem(position, content, minutes);
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
