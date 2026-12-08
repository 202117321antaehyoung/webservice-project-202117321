package kr.ac.jbnu.ath.webserviceproject202117321.routine.dto;

import java.util.List;

/** 일차 하나. rest가 true면 쉬는 날이고 할 일을 넣지 않는다 */
public record DayRequest(Boolean rest, List<ItemRequest> items) {
}
