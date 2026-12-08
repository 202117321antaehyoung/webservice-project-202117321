package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import java.util.List;

/** 교환 규칙의 기준값 (design.md 6장 "교환"). 기준값은 이 한 곳에 모아 둔다 */
public final class SwapRules {

    /** 고를 수 있는 교환 기간(일). 서로 같은 만큼 해 주는 맛보기라서 짧고 정해진 길이만 */
    public static final List<Integer> DURATIONS = List.of(1, 3, 7);

    /** 교환 시작일은 내일부터 며칠 뒤까지 고를 수 있는지 (상대가 답할 시간이 있도록 오늘은 안 됨) */
    public static final int MAX_START_AFTER_DAYS = 7;

    private SwapRules() {
    }
}
