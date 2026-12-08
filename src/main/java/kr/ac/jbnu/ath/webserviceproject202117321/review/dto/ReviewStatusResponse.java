package kr.ac.jbnu.ath.webserviceproject202117321.review.dto;

import java.time.LocalDateTime;

/**
 * 도전 상세에 넣는 후기 상태 (화면이 후기 칸·하트 버튼을 보여 줄지 정함. 실제 허용 여부는 저장할 때 서버가 다시 검사한다).
 *
 * @param canWrite   지금 후기를 남길 수 있는지 (끝까지 간 도전이고 아직 후기가 없음)
 * @param canHeart   후기와 함께 하트도 줄 수 있는지
 * @param heartGuide 후기는 되지만 하트는 안 될 때 그 이유. 그 밖에는 null
 * @param written    이미 남긴 내 후기. 없으면 null
 */
public record ReviewStatusResponse(boolean canWrite, boolean canHeart, String heartGuide, Written written) {

    /** 내가 남긴 후기 */
    public record Written(Long id, boolean hearted, String comment, LocalDateTime createdAt) {
    }

    public static final ReviewStatusResponse CLOSED = new ReviewStatusResponse(false, false, null, null);
}
