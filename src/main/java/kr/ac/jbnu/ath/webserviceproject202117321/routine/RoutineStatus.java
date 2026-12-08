package kr.ac.jbnu.ath.webserviceproject202117321.routine;

/** 루틴 공개 상태 (design.md 5-5) */
public enum RoutineStatus {

    /** 목록에 나오고 누구나 볼 수 있음 */
    PUBLIC,
    /** 작성자만 볼 수 있음 */
    PRIVATE,
    /** 관리자가 숨김 (작성자만 볼 수 있고 사유가 보임) */
    HIDDEN,
    /** 작성자가 삭제했지만 도전 기록이 있어서 행은 남겨 둠 (아무도 볼 수 없음) */
    DELETED
}
