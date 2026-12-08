package kr.ac.jbnu.ath.webserviceproject202117321.trial.dto;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewStatusResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.dto.DayStatResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.DayState;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.Trial;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialDayRepository.DayRecord;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialItemRepository.ItemRecord;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialRules;

/**
 * 도전 상세: 요약 + 일차별 체크리스트와 일차 상태(완료·놓침·오늘·예정·쉬는 날·그만둠).
 * M3-3: 오늘 일차의 전체 달성률(예: "오늘 12일차 · 전체 82%, 50명 중 41명")과 후기 상태를 함께 보낸다.
 *
 * @param todayStat 오늘 일차를 맞은 사람들의 달성률. 진행 중이고 오늘이 할 일이 있는 날일 때만, 그 밖에는 null
 * @param review    후기·하트를 남길 수 있는지와 이미 남긴 후기
 */
public record TrialDetailResponse(TrialSummaryResponse trial, List<DayResponse> days, DayStatResponse todayStat,
                                  ReviewStatusResponse review) {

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

    public static TrialDetailResponse of(Trial trial, LocalDate today, List<DayRecord> records, List<ItemRecord> items,
                                         DayStatResponse todayStat, ReviewStatusResponse review) {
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
        return new TrialDetailResponse(TrialSummaryResponse.of(trial, today, todayDone), days, todayStat, review);
    }
}
