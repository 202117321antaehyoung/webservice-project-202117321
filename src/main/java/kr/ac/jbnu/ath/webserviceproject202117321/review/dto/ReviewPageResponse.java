package kr.ac.jbnu.ath.webserviceproject202117321.review.dto;

import java.util.List;

/** 후기 목록 한 쪽 (20개씩, 최신순). hasNext가 true면 page + 1로 다음 쪽을 부른다 */
public record ReviewPageResponse(List<ReviewResponse> items, int page, boolean hasNext) {
}
