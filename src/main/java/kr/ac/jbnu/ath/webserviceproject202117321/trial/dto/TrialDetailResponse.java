package kr.ac.jbnu.ath.webserviceproject202117321.trial.dto;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import kr.ac.jbnu.ath.webserviceproject202117321.trial.DayState;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.Trial;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialDayRepository.DayRecord;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialItemRepository.ItemRecord;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialRules;

/**
 * 도전 상세: 요약 + 일차별 체크리스트와 일차 상태(완료·놓침·오늘·예정·쉬는 날·그만둠).
 * 오늘 일차의 전체 달성률("50명 중 41명")은 통계 단계(M3-3)에서 추가한다.
 */
public record TrialDetailResponse(TrialSummaryResponse trial, List<DayResponse> days) {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    /**
     * 일차 하나.
     *
     * @param requiredCount 완료에 필요한 체크 수(70% 올림). 쉬는 날은 0
     */
    public record DayResponse(int dayNo, LocalDate date, DayState state, String stateLabel,
                              int checkedCount, int totalCount, int requiredCount, List<ItemResponse> items) {
    }

    /** 할 일 하나. id는 체크·해제 요청에 쓴다. 시각이 없으면 startTime = null */
    public record ItemResponse(long id, String startTime, String content, boolean checked) {
    }

    public static TrialDetailResponse of(Trial trial, LocalDate today, List<DayRecord> records, List<ItemRecord> items) {
        Map<Integer, DayRecord> recordByDay = new HashMap<>();
        for (DayRecord record : records) {
            recordByDay.put(record.dayNo(), record);
        }
        List<List<ItemResponse>> itemsByDay = new ArrayList<>();
        for (int i = 0; i < trial.getDurationDays(); i++) {
            itemsByDay.add(new ArrayList<>());
        }
        for (ItemRecord item : items) {
            String time = item.startTime() == null ? null : item.startTime().format(HH_MM);
            itemsByDay.get(item.dayNo() - 1).add(new ItemResponse(item.id(), time, item.content(), item.checked()));
        }

        List<DayResponse> days = new ArrayList<>(trial.getDurationDays());
        for (int dayNo = 1; dayNo <= trial.getDurationDays(); dayNo++) {
            DayRecord record = recordByDay.get(dayNo);
            DayState state = DayState.of(trial, record, today);
            List<ItemResponse> dayItems = itemsByDay.get(dayNo - 1);
            int checked = (int) dayItems.stream().filter(ItemResponse::checked).count();
            int required = record == null ? 0 : TrialRules.requiredChecks(dayItems.size());
            days.add(new DayResponse(dayNo, trial.dateOf(dayNo), state, state.label(),
                    checked, dayItems.size(), required, List.copyOf(dayItems)));
        }

        DayRecord todayRecord = recordByDay.get(trial.dayNoOn(today));
        Boolean todayDone = todayRecord == null ? null : todayRecord.done();
        return new TrialDetailResponse(TrialSummaryResponse.of(trial, today, todayDone), days);
    }
}
