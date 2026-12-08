package kr.ac.jbnu.ath.webserviceproject202117321.stats;

/**
 * 일차별 달성률 하나: 루틴의 n일차를 맞은 사람(사람마다 최근 도전 1건) 중 그 일차를 그날 완료한 사람.
 * 예: 12일차 reached 50, done 41 → 82%
 */
public record DayStat(int dayNo, int reached, int done) {

    /** 맞은 사람이 5명 이상이라 %를 보여 줘도 되는지 (그 전에는 "4명 중 3명"처럼 사람 수만) */
    public boolean shown() {
        return reached >= StatsRules.MIN_SHOWN;
    }

    /** 달성률(%). 5명 미만이면 null */
    public Integer rate() {
        return shown() ? StatsRules.percent(done, reached) : null;
    }
}
