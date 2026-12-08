package kr.ac.jbnu.ath.webserviceproject202117321.stats;

/**
 * 통계·하트·칭호의 기준값 (design.md 6장). 실제 운영 데이터를 보고 바꿀 수 있게 이 한 곳에 모아 둔다 (14장 제한사항).
 * 비율 비교는 소수 없이 정수로 한다: "a가 b의 p% 이상" ⇔ a × 100 ≥ b × p
 */
public final class StatsRules {

    /** 완주율·달성률(끝난 도전 수)과 일차별 달성률(맞은 사람 수)을 %로 보여 주는 최소 건수. 그 전에는 건수만 */
    public static final int MIN_SHOWN = 5;

    /** 검증된 루틴: 끝난 도전 10건 이상 + 완주율·달성률 모두 70% 이상 */
    public static final int VERIFIED_ROUTINE_MIN = 10;

    /** 검증된 작성자: 자기 루틴들을 합쳐 끝난 도전 20건 이상 + 완주율·달성률 모두 70% 이상 */
    public static final int VERIFIED_AUTHOR_MIN = 20;

    public static final int VERIFIED_PERCENT = 70;

    /** 하트: 루틴 전체(FULL)를 완주하고 달성률이 70% 이상인 도전만 */
    public static final int HEART_PERCENT = 70;

    /** 칭호: 7일 이상 루틴을 달성률 80% 이상으로 완주한 서로 다른 루틴 수 (단계는 Title) */
    public static final int TITLE_MIN_DAYS = 7;
    public static final int TITLE_PERCENT = 80;

    /** 이번 주 인기 = 최근 7일 동안 받은 하트 수 */
    public static final int WEEKLY_DAYS = 7;

    private StatsRules() {
    }

    /** a가 b의 percent% 이상인지 (정수 계산). b가 0이면 false */
    public static boolean atLeast(long part, long whole, int percent) {
        return whole > 0 && part * 100 >= whole * percent;
    }

    /** 화면에 보여 줄 % = a × 100 / b (내림). 내림이라서 화면에 70%로 보이면 실제로도 70% 이상이다 */
    public static int percent(long part, long whole) {
        return whole == 0 ? 0 : (int) (part * 100 / whole);
    }
}
