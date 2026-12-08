package kr.ac.jbnu.ath.webserviceproject202117321.support;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 루틴 등록 요청 본문을 짧게 만드는 도우미 (테스트 전용) */
public final class RoutineFixtures {

    private RoutineFixtures() {
    }

    /** 할 일이 있는 일차: day("단어 50개", "듣기 1회") */
    public static Map<String, Object> day(String... contents) {
        List<Map<String, Object>> items = Arrays.stream(contents)
                .map(content -> Map.<String, Object>of("content", content))
                .toList();
        return Map.of("rest", false, "items", items);
    }

    /** 시각이 있는 할 일 하나짜리 일차 */
    public static Map<String, Object> timedDay(String startTime, String content) {
        return Map.of("rest", false, "items", List.of(Map.of("startTime", startTime, "content", content)));
    }

    /** 쉬는 날 */
    public static Map<String, Object> restDay() {
        return Map.of("rest", true, "items", List.of());
    }

    /** 매일 할 일이 하나씩 있는 n일 */
    public static List<Map<String, Object>> everyday(int n) {
        List<Map<String, Object>> days = new ArrayList<>(n);
        for (int i = 1; i <= n; i++) {
            days.add(day(i + "일차 할 일"));
        }
        return days;
    }

    /** 루틴 본문. 기간(durationDays)은 일차 수로 채운다 */
    public static Map<String, Object> routine(String title, String category, int dailyMinutes,
                                              List<Map<String, Object>> days) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("description", "테스트용 루틴 설명");
        body.put("goal", "테스트 목표");
        body.put("category", category);
        body.put("durationDays", days.size());
        body.put("dailyMinutes", dailyMinutes);
        body.put("days", days);
        return body;
    }

    /** 공부 분야, 하루 30분, 매일 할 일 1개인 n일 루틴 */
    public static Map<String, Object> simple(String title, int n) {
        return routine(title, "STUDY", 30, everyday(n));
    }

    /** 본문의 한 칸만 바꾼 복사본 */
    public static Map<String, Object> with(Map<String, Object> body, String key, Object value) {
        Map<String, Object> copy = new LinkedHashMap<>(body);
        copy.put(key, value);
        return copy;
    }
}
