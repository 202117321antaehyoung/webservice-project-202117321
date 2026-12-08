package kr.ac.jbnu.ath.webserviceproject202117321.trial.dto;

/**
 * 체크·해제 결과와 그 일차의 진행 상황.
 * canComplete가 true면 화면이 "오늘 완료" 버튼을 켠다 (서버는 완료 요청 때 다시 검사함).
 */
public record CheckResponse(
        long itemId,
        int dayNo,
        boolean checked,
        int checkedCount,
        int totalCount,
        int requiredCount,
        boolean canComplete
) {
}
