package kr.ac.jbnu.ath.webserviceproject202117321.stats;

/**
 * 공개 루틴 목록 조건 (design.md 6장 "목록"). 값이 null인 거르기는 쓰지 않는다.
 *
 * @param sort         new(새 루틴) / total(누적 인기) / weekly(이번 주 인기)
 * @param category     분야 이름 (STUDY 등)
 * @param verifiedOnly 검증된 루틴만
 */
public record PublicRoutineQuery(String sort, String category, Integer minDays, Integer maxDays,
                                 Integer maxMinutes, boolean verifiedOnly, int page, int pageSize) {
}
