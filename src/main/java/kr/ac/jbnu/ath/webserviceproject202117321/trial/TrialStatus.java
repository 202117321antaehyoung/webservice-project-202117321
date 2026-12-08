package kr.ac.jbnu.ath.webserviceproject202117321.trial;

/** 도전 상태 (design.md 5-1). ACTIVE 말고는 모두 끝난 상태라서 다시 바뀌지 않는다 */
public enum TrialStatus {

    /** 진행 중. 시작일 전이면 화면에서 "예정"으로 보여 준다 */
    ACTIVE,
    /** 마지막 일차까지 감 = 완주 (맛보기면 "맛보기 완료"). 놓친 날이 있어도 완주다 */
    COMPLETED,
    /** 시작한 뒤에 스스로 그만둠 = 중도 포기 (통계에 들어감) */
    QUIT,
    /** 시작 전에 그만둠 = 취소 (통계에 안 들어감) */
    CANCELED
}
