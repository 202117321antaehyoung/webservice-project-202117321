package kr.ac.jbnu.ath.webserviceproject202117321.stats.dto;

import kr.ac.jbnu.ath.webserviceproject202117321.stats.DayStat;

/**
 * 일차별 달성률 한 줄 {dayNo, reached, done, rate}. 예: 12일차 50명 중 41명 → rate 82.
 * 맞은 사람이 5명 미만이면 rate = null (화면은 "4명 중 3명"처럼 사람 수만 보여 줌)
 */
public record DayStatResponse(int dayNo, int reached, int done, Integer rate) {

    public static DayStatResponse from(DayStat stat) {
        return new DayStatResponse(stat.dayNo(), stat.reached(), stat.done(), stat.rate());
    }
}
