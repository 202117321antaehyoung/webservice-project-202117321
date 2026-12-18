package kr.ac.jbnu.ath.webserviceproject202117321.support;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 루틴 등록 요청 본문을 짧게 만드는 도우미 (테스트 전용) */
public final class RoutineFixtures {

    /** day()로 만든 할 일의 기본 걸리는 시간(분) */
    public static final int DEFAULT_MINUTES = 10;

    private RoutineFixtures() {
    }

    /** 할 일 하나: 무엇을, 얼마나(분) */
    public static Map<String, Object> item(String content, Integer minutes) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("content", content);
        item.put("minutes", minutes);
        return item;
    }

    /** 할 일이 있는 일차: day("단어 50개", "듣기 1회"). 할 일마다 10분 (routine()은 하루 시간에 맞춰 다시 나눈다) */
    public static Map<String, Object> day(String... contents) {
        List<Map<String, Object>> items = Arrays.stream(contents)
                .map(content -> item(content, DEFAULT_MINUTES))
                .toList();
        return Map.of("rest", false, "items", items);
    }

    /** 할 일을 직접 정한 일차: dayOf(item("단어 50개", 30), item("듣기 1회", 20)) */
    @SafeVarargs
    public static Map<String, Object> dayOf(Map<String, Object>... items) {
        return Map.of("rest", false, "items", List.of(items));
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

    /**
     * 일수 루틴 본문. 기간(durationDays)은 일차 수, 사이클은 기간(최대 31일).
     * 할 일이 있는 날마다 할 일 시간의 합이 dailyMinutes가 되게 나눠 넣는다 → 서버가 계산하는 하루 시간 = dailyMinutes
     */
    public static Map<String, Object> routine(String title, String category, int dailyMinutes,
                                              List<Map<String, Object>> days) {
        return routineOf(title, category, spread(days, dailyMinutes));
    }

    /** 일수 루틴 본문. 할 일 시간은 넣은 그대로 보낸다 */
    public static Map<String, Object> routineOf(String title, String category, List<Map<String, Object>> days) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("description", "테스트용 루틴 설명");
        body.put("category", category);
        body.put("scheduleType", "DAYS");
        body.put("durationDays", days.size());
        body.put("cycleDays", Math.min(days.size(), 31));
        body.put("days", days);
        return body;
    }

    /** 요일 루틴 본문: weeks주 동안 월~토 할 일 하나(10분), 일요일은 쉬는 날 → 마지막 일차가 쉬는 날 */
    public static Map<String, Object> weekRoutine(String title, String category, int weeks) {
        List<Map<String, Object>> days = new ArrayList<>(weeks * 7);
        for (int w = 1; w <= weeks; w++) {
            for (int d = 1; d <= 7; d++) {
                days.add(d == 7 ? restDay() : day(w + "주차 " + d + "번째 날 할 일"));
            }
        }
        Map<String, Object> body = routineOf(title, category, days);
        body.put("scheduleType", "WEEK");
        body.put("cycleDays", 7);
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

    /** 할 일이 있는 날마다 dailyMinutes를 할 일 수로 나눠 넣는다 (나머지는 앞 할 일부터 1분씩) */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> spread(List<Map<String, Object>> days, int dailyMinutes) {
        List<Map<String, Object>> result = new ArrayList<>(days.size());
        for (Map<String, Object> day : days) {
            List<Map<String, Object>> items = (List<Map<String, Object>>) day.get("items");
            if (Boolean.TRUE.equals(day.get("rest")) || items == null || items.isEmpty()) {
                result.add(day);
                continue;
            }
            int count = items.size();
            List<Map<String, Object>> spreadItems = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int minutes = dailyMinutes / count + (i < dailyMinutes % count ? 1 : 0);
                spreadItems.add(item((String) items.get(i).get("content"), minutes));
            }
            result.add(Map.of("rest", false, "items", spreadItems));
        }
        return result;
    }
}
