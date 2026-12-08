package kr.ac.jbnu.ath.webserviceproject202117321.review.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 후기·하트 요청 {hearted, comment}.
 * 한 줄 평은 0~200자라서 하트만 줄 수도 있다. 다만 한 줄 평도 하트도 없는 후기는 서비스가 400으로 돌려보낸다
 */
public record ReviewRequest(
        @NotNull(message = "하트를 줄지(hearted: true 또는 false) 골라 주세요.")
        Boolean hearted,

        @Size(max = 200, message = "한 줄 평은 200자 이하로 써 주세요.")
        String comment
) {
}
