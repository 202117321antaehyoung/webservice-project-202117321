package kr.ac.jbnu.ath.webserviceproject202117321.stats;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 통계 기준값과 계산 (스프링 없이 도는 단위 테스트). 경계값 바로 위·아래를 확인한다 */
@DisplayName("통계 규칙 계산")
class StatsRulesTest {

    @Test
    @DisplayName("칭호 단계: 0개 없음 / 1~4개 새싹 / 5~14개 꾸준러 / 15~29개 루틴 장인 / 30개 이상 루틴 마스터")
    void titleSteps() {
        assertThat(Title.of(0)).isNull();
        assertThat(Title.of(1)).isEqualTo(Title.SPROUT);
        assertThat(Title.of(4)).isEqualTo(Title.SPROUT);
        assertThat(Title.of(5)).isEqualTo(Title.STEADY);
        assertThat(Title.of(14)).isEqualTo(Title.STEADY);
        assertThat(Title.of(15)).isEqualTo(Title.CRAFTER);
        assertThat(Title.of(29)).isEqualTo(Title.CRAFTER);
        assertThat(Title.of(30)).isEqualTo(Title.MASTER);
        assertThat(Title.labelOf(Title.of(30))).isEqualTo("루틴 마스터");
        assertThat(Title.labelOf(null)).isNull();
    }

    @Test
    @DisplayName("'a가 b의 70% 이상'을 소수 없이 비교: 7/10 참, 69/100 거짓, 분모 0은 거짓 / 보이는 %는 내림(2/3 → 66)")
    void integerRatio() {
        assertThat(StatsRules.atLeast(7, 10, 70)).isTrue();
        assertThat(StatsRules.atLeast(69, 100, 70)).isFalse();
        assertThat(StatsRules.atLeast(0, 0, 70)).isFalse();
        assertThat(StatsRules.atLeast(8, 10, 80)).isTrue();
        assertThat(StatsRules.percent(2, 3)).isEqualTo(66);
        assertThat(StatsRules.percent(0, 0)).isZero();
    }

    @Test
    @DisplayName("고비 일차: %로 보이는 일차(5명 이상) 중 가장 낮은 일차, 같으면 앞 일차 / 4명뿐인 일차는 0%여도 제외 / "
            + "보이는 일차가 없거나 하나뿐이거나 모두 같은 %면 없음")
    void hardestDay() {
        List<DayStat> stats = List.of(
                new DayStat(1, 10, 9),  // 90%
                new DayStat(2, 10, 6),  // 60%
                new DayStat(3, 4, 0),   // 4명 → % 없음
                new DayStat(4, 5, 3));  // 60% (2일차와 같음 → 앞 일차)
        assertThat(StatsService.hardestDay(stats)).get().extracting(DayStat::dayNo).isEqualTo(2);
        assertThat(StatsService.hardestDay(List.of(new DayStat(1, 4, 0)))).isEmpty();
        // 1일 루틴: 보이는 일차가 하나뿐 → 100%인 날을 "고비"라고 하지 않음
        assertThat(StatsService.hardestDay(List.of(new DayStat(1, 10, 10)))).isEmpty();
        // 모두 같은 % (80%, 80%) → 더 힘든 날이 없음. 4명뿐인 일차(0%)는 비교에서 빠짐
        assertThat(StatsService.hardestDay(List.of(
                new DayStat(1, 5, 4), new DayStat(2, 10, 8), new DayStat(3, 4, 0)))).isEmpty();
    }

    @Test
    @DisplayName("끝난 도전 5건 미만이면 완주율·달성률 null, 검증 기준은 루틴 10건·작성자 20건")
    void endedTrialsThresholds() {
        EndedTrials four = new EndedTrials(4, 4, 40, 40);
        assertThat(four.completionRate()).isNull();
        assertThat(four.achievementRate()).isNull();

        EndedTrials ten = new EndedTrials(10, 7, 70, 100);
        assertThat(ten.completionRate()).isEqualTo(70);
        assertThat(ten.verified(StatsRules.VERIFIED_ROUTINE_MIN)).isTrue();
        assertThat(ten.verified(StatsRules.VERIFIED_AUTHOR_MIN)).isFalse();
    }
}
