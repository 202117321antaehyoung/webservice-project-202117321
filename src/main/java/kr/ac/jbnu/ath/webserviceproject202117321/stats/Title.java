package kr.ac.jbnu.ath.webserviceproject202117321.stats;

/**
 * 칭호: 다른 사람의 7일 이상 루틴을 달성률 80% 이상으로 완주한 "서로 다른 루틴" 수에 따라 닉네임 옆에 붙는다 (design.md 2장).
 * 저장하지 않고 도전 기록에서 그때그때 센다. 단계 기준값은 여기 한 곳에만 둔다.
 */
public enum Title {

    SPROUT("새싹", 1),
    STEADY("꾸준러", 5),
    CRAFTER("루틴 장인", 15),
    MASTER("루틴 마스터", 30);

    private final String label;
    private final int minRoutines;

    Title(String label, int minRoutines) {
        this.label = label;
        this.minRoutines = minRoutines;
    }

    public String label() {
        return label;
    }

    /** 센 루틴 수로 받을 수 있는 가장 높은 칭호. 하나도 없으면 null */
    public static Title of(int routineCount) {
        Title result = null;
        for (Title title : values()) { // 낮은 단계부터 차례로 보며, 기준을 넘는 마지막 단계를 고른다
            if (routineCount >= title.minRoutines) {
                result = title;
            }
        }
        return result;
    }

    /** 응답에 넣을 이름 (칭호가 없으면 null) */
    public static String labelOf(Title title) {
        return title == null ? null : title.label;
    }
}
