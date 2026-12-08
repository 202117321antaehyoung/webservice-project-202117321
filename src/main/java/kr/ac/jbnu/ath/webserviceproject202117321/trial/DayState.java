package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import java.time.LocalDate;

import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialDayRepository.DayRecord;

/** 도전 상세 화면의 일차 상태 (design.md 5-1). 저장하지 않고 일차 기록과 오늘 날짜로 계산한다 */
public enum DayState {

    DONE("완료"),
    /** 날짜가 지났는데 완료하지 못함. 다시 완료할 수 없지만 도전은 이어진다 */
    MISSED("놓침"),
    TODAY("오늘"),
    UPCOMING("예정"),
    REST("쉬는 날"),
    /** 그만둔(중도 포기·취소) 뒤에 남은 일차 */
    STOPPED("그만둠");

    private final String label;

    DayState(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /**
     * 일차 하나의 상태.
     *
     * @param record 그 일차의 기록. null이면 할 일이 없는 쉬는 날
     */
    public static DayState of(Trial trial, DayRecord record, LocalDate today) {
        if (record == null) {
            return REST;
        }
        if (record.done()) {
            return DONE;
        }
        LocalDate date = record.dayDate();
        return switch (trial.statusOn(today)) {
            case ACTIVE -> date.isBefore(today) ? MISSED : date.isEqual(today) ? TODAY : UPCOMING;
            // 완주했으면 모든 일차의 날짜가 이미 왔다 → 완료하지 않은 일차는 놓친 날
            case COMPLETED -> MISSED;
            // 그만뒀으면 그만둔 날 전까지는 놓친 날, 그날부터는 "그만둠"
            case QUIT, CANCELED -> date.isBefore(trial.getEndedAt().toLocalDate()) ? MISSED : STOPPED;
        };
    }
}
