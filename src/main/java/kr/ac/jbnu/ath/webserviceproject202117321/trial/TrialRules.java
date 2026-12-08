package kr.ac.jbnu.ath.webserviceproject202117321.trial;

/**
 * 도전 규칙의 기준값과 비율 계산 (design.md 6장 "도전").
 * 기준값은 실제 운영 데이터를 보고 바꿀 수 있게 이 한 곳에 모아 둔다 (14장 제한사항).
 * 비율은 소수 없이 정수로만 계산한다.
 */
public final class TrialRules {

    /** 한 사람이 동시에 진행할 수 있는 도전 수 */
    public static final int MAX_ACTIVE_TRIALS = 10;

    /** 따라 하기 시작일은 오늘부터 며칠 뒤까지 고를 수 있는지 */
    public static final int MAX_START_AFTER_DAYS = 7;

    private TrialRules() {
    }

    /**
     * 일차를 완료하려면 체크해야 하는 할 일 수 = 전체의 70% 이상(올림).
     * 정수 계산: (전체 × 7 + 9) / 10. 예: 3개 → 3개(2.1 올림), 5개 → 4개(3.5 올림), 10개 → 7개
     */
    public static int requiredChecks(int totalItems) {
        return (totalItems * 7 + 9) / 10;
    }

    /**
     * 화면에 보여 줄 % = a × 100 / b (내림).
     * 내림이라서 화면에 70%로 보이면 실제로도 70% 이상이다. b가 0이면 0%
     */
    public static int percent(int part, int whole) {
        return whole == 0 ? 0 : part * 100 / whole;
    }
}
