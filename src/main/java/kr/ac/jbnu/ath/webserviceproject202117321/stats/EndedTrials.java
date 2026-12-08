package kr.ac.jbnu.ath.webserviceproject202117321.stats;

/**
 * 끝난 도전(완주 + 중도 포기, FULL만, 사람마다 최근 1건)을 합친 숫자. 루틴 하나 또는 작성자 한 명의 기록이다.
 * 취소한 도전과 맛보기는 처음부터 세지 않는다 (design.md 2장 "완주율").
 *
 * @param endedCount     끝난 도전 수 (완주율의 분모)
 * @param completedCount 그중 완주 수 (완주율의 분자)
 * @param doneDays       완료한 일차 수 합 (달성률의 분자)
 * @param workDays       할 일이 있는 일차 수 합 (달성률의 분모. 중도 포기한 도전의 남은 일차도 들어감)
 */
public record EndedTrials(int endedCount, int completedCount, long doneDays, long workDays) {

    public static final EndedTrials NONE = new EndedTrials(0, 0, 0, 0);

    /** 끝난 도전이 5건 이상이라 %를 보여 줘도 되는지 (그 전에는 건수만) */
    public boolean shown() {
        return endedCount >= StatsRules.MIN_SHOWN;
    }

    /** 완주율(%). 5건 미만이면 null */
    public Integer completionRate() {
        return shown() ? StatsRules.percent(completedCount, endedCount) : null;
    }

    /** 달성률(%). 5건 미만이면 null */
    public Integer achievementRate() {
        return shown() ? StatsRules.percent(doneDays, workDays) : null;
    }

    /** 검증 기준: 끝난 도전이 minEnded건 이상이고 완주율·달성률이 모두 70% 이상 (루틴 10건, 작성자 20건) */
    public boolean verified(int minEnded) {
        return endedCount >= minEnded
                && StatsRules.atLeast(completedCount, endedCount, StatsRules.VERIFIED_PERCENT)
                && StatsRules.atLeast(doneDays, workDays, StatsRules.VERIFIED_PERCENT);
    }
}
