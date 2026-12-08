package kr.ac.jbnu.ath.webserviceproject202117321.review.dto;

import java.time.LocalDateTime;

/**
 * 후기 한 건 (후기 목록의 한 줄, 후기 저장 응답).
 *
 * @param achievementRate 그 도전의 달성률(%)
 * @param taste           맛보기 후기인지 (화면에 "맛보기 N일" 표시)
 * @param tasteDays       맛보기 일수. 맛보기가 아니면 null
 */
public record ReviewResponse(
        Long id,
        ReviewerResponse reviewer,
        boolean hearted,
        String comment,
        int achievementRate,
        boolean taste,
        Integer tasteDays,
        LocalDateTime createdAt
) {
}
