package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/**
 * 기간 방식 (design.md 12-4).
 * DAYS = 일수로 (1~365일, 사이클 1~31일), WEEK = 요일로 (월~일 한 주가 한 사이클, 기간은 7일의 배수, 월요일에만 시작)
 */
public enum ScheduleType {

    DAYS("일수"),
    WEEK("요일");

    /** 요일 루틴의 한 사이클 = 한 주 */
    public static final int WEEK_DAYS = 7;

    private final String label;

    ScheduleType(String label) {
        this.label = label;
    }

    /** 화면에 보여 줄 한국어 이름 */
    public String label() {
        return label;
    }

    /**
     * 이 방식의 루틴을 그 날짜에 시작할 수 있는지.
     * 요일 루틴은 월요일에만: 1일차 = 월요일이어야 월~일에 맞춰 적은 할 일이 실제 요일과 맞는다
     */
    public boolean canStartOn(LocalDate date) {
        return this != WEEK || date.getDayOfWeek() == DayOfWeek.MONDAY;
    }

    /** from부터 가장 가까운 월요일 (from이 월요일이면 그날). 시작일 안내 문구에 쓴다 */
    public static LocalDate firstMondayFrom(LocalDate from) {
        return from.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }
}
