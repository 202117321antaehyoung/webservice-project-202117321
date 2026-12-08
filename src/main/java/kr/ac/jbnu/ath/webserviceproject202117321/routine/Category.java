package kr.ac.jbnu.ath.webserviceproject202117321.routine;

/** 루틴 분야 (design.md 2장). 목록 거르기와 교환 상대 고르기에 쓴다 */
public enum Category {

    STUDY("공부"),
    WORKOUT("운동"),
    LIFESTYLE("생활 습관"),
    MIND("마음 관리"),
    DAILY("하루 루틴");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    /** 화면에 보여 줄 한국어 이름 */
    public String label() {
        return label;
    }
}
