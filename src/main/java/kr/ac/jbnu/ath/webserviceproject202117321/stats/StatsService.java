package kr.ac.jbnu.ath.webserviceproject202117321.stats;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 통계·칭호·검증 계산 (design.md 6장). 조회만 하고 아무것도 저장하지 않는다.
 * "오늘"과 "최근 7일"은 주입한 Clock으로 정한다 → 테스트에서 날짜를 옮겨 확인할 수 있다.
 * 트랜잭션은 부르는 쪽(루틴·도전·후기 서비스)의 것을 함께 쓴다.
 */
@Service
@RequiredArgsConstructor
public class StatsService {

    private final StatsRepository statsRepository;
    private final Clock clock;

    /** 여러 루틴의 통계를 한꺼번에 (목록 한 쪽 = 쿼리 3번). 기록이 없는 루틴은 0으로 채운다 */
    public Map<Long, RoutineStats> routineStats(Collection<Long> routineIds) {
        LocalDate today = LocalDate.now(clock);
        Map<Long, EndedTrials> ended = statsRepository.endedByRoutine(routineIds, today);
        Map<Long, Integer> active = statsRepository.activeCounts(routineIds, today);
        Map<Long, Integer> weekly = statsRepository.heartsSince(routineIds, weekStart());

        Map<Long, RoutineStats> result = new HashMap<>();
        for (Long id : routineIds) {
            result.put(id, new RoutineStats(ended.getOrDefault(id, EndedTrials.NONE),
                    active.getOrDefault(id, 0), weekly.getOrDefault(id, 0)));
        }
        return result;
    }

    /** 루틴 하나의 통계 */
    public RoutineStats routineStats(Long routineId) {
        return routineStats(Set.of(routineId)).get(routineId);
    }

    /** 루틴의 일차별 달성률 (맞은 사람이 있는 일차만, 일차 순) */
    public List<DayStat> dayStats(Long routineId) {
        return statsRepository.dayStats(routineId, LocalDate.now(clock), null);
    }

    /** 루틴의 한 일차의 달성률 (도전 상세의 "오늘 일차 전체 달성률"). 맞은 사람이 없으면 0명 */
    public DayStat dayStat(Long routineId, int dayNo) {
        return statsRepository.dayStats(routineId, LocalDate.now(clock), dayNo).stream()
                .findFirst()
                .orElse(new DayStat(dayNo, 0, 0));
    }

    /**
     * 고비 일차: 달성률을 %로 보여 주는 일차(맞은 사람 5명 이상) 중 보이는 %가 가장 낮은 일차.
     * 같으면 앞 일차 (dayStats가 일차 순이라 처음 찾은 것을 유지).
     * 보이는 일차가 하나뿐이거나 모두 같은 %면 "더 힘든 날"이 없으므로 비어 있음 (M3-4: 1일 루틴의 100% 일차가 고비로 보이던 문제)
     */
    public static Optional<DayStat> hardestDay(List<DayStat> dayStats) {
        DayStat hardest = null;
        int highestRate = -1;
        for (DayStat stat : dayStats) {
            if (!stat.shown()) {
                continue;
            }
            if (hardest == null || stat.rate() < hardest.rate()) {
                hardest = stat;
            }
            highestRate = Math.max(highestRate, stat.rate());
        }
        // 가장 낮은 일차가 다른 일차보다 실제로 낮을 때만 고비 일차로 보여 준다
        return hardest != null && hardest.rate() < highestRate ? Optional.of(hardest) : Optional.empty();
    }

    /** 여러 사람의 칭호 (쿼리 1번). 칭호가 없는 사람은 결과에 없다 */
    public Map<Long, Title> titles(Collection<Long> userIds) {
        Map<Long, Title> result = new HashMap<>();
        statsRepository.titleRoutineCounts(userIds, LocalDate.now(clock))
                .forEach((userId, count) -> {
                    Title title = Title.of(count);
                    if (title != null) {
                        result.put(userId, title);
                    }
                });
        return result;
    }

    /** 한 사람의 칭호 (없으면 null) */
    public Title titleOf(Long userId) {
        return titles(Set.of(userId)).get(userId);
    }

    /** 여러 작성자의 기록: 자기 루틴들을 합친 끝난 도전 (검증된 작성자 판단). 기록이 없는 사람은 결과에 없다 */
    public Map<Long, EndedTrials> authorRecords(Collection<Long> ownerIds) {
        return statsRepository.endedByOwner(ownerIds, LocalDate.now(clock));
    }

    /** 한 작성자의 기록 */
    public EndedTrials authorRecordOf(Long ownerId) {
        return authorRecords(Set.of(ownerId)).getOrDefault(ownerId, EndedTrials.NONE);
    }

    /** 공개 루틴 목록 한 쪽의 루틴 번호 (정렬 순서대로, 다음 쪽 확인용으로 pageSize + 1개까지) */
    public List<Long> publicRoutineIds(PublicRoutineQuery query) {
        return statsRepository.publicRoutineIds(query, LocalDate.now(clock), weekStart());
    }

    /** 이번 주 인기의 기준: 지금부터 7일(7 × 24시간) 전 */
    private LocalDateTime weekStart() {
        return LocalDateTime.now(clock).minusDays(StatsRules.WEEKLY_DAYS);
    }
}
