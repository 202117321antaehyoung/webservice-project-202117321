package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

/**
 * 할 일 하나: 무엇을(content) 얼마나(minutes, 1~600분). 몇 시에 할지는 사람마다 달라서 받지 않는다 (12-4).
 * 걸리는 시간은 선택이다: 시간이 분명하지 않은 할 일도 있어서 비워 둘 수 있다(null, 12-5)
 */
public record ItemRequest(String content, Integer minutes) {
}
