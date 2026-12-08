package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

/** 할 일 하나. startTime은 "07:30"처럼 시:분이고 없어도 된다 */
public record ItemRequest(String startTime, String content) {
}
