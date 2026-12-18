package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Routine;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * trials 테이블 (Flyway V3__create_trials.sql). 도전 한 건 = "누가, 언제부터, 누구의 루틴을 해 본다".
 *
 * <p>사용자·루틴은 번호만 저장한다(연관 엔티티로 읽지 않음). 루틴 제목·분야는 시작할 때 복사해 두어서,
 * 루틴이 나중에 바뀌거나 삭제돼도 도전 기록은 시작할 때 모습 그대로 보인다.
 * 일차별 완료 기록(trial_days)과 체크리스트(trial_items)는 행이 많아서 JDBC 저장소가 따로 다룬다.
 *
 * <p>날짜 규칙: n일차의 날짜 = 시작일 + (n − 1)일, 오늘 일차 = 오늘 − 시작일 + 1.
 */
@Entity
@Table(name = "trials")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "routine_id", nullable = false)
    private Long routineId;

    @Column(name = "routine_owner_id", nullable = false)
    private Long routineOwnerId;

    /** 교환 도전일 때만 값이 있다 (M4) */
    @Column(name = "swap_id")
    private Long swapId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private TrialMode mode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private TrialScope scope;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Category category;

    @Column(name = "routine_title", nullable = false, length = 40)
    private String routineTitle;

    /** 이 도전의 일수 (따라 하기 = 루틴 기간, 교환 = 교환 기간) */
    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** 마지막 일차의 날짜. 이 날짜가 지나면(오늘 > end_date) 끝난 도전이다 */
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** 할 일이 있는 일차 수 (쉬는 날 제외) = 달성률의 분모 */
    @Column(name = "work_days", nullable = false)
    private int workDays;

    /** 완료한 일차 수 = 달성률의 분자. 일차 완료 때 trial_days와 같은 트랜잭션에서 +1 */
    @Column(name = "done_days", nullable = false)
    private int doneDays;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private TrialStatus status;

    /** 진행 중일 때만 "사용자ID:루틴ID", 끝나면 null. DB 유니크 제약이 같은 루틴 도전 2개를 막는다 */
    @Column(name = "active_key", length = 41)
    private String activeKey;

    /** 낙관적 잠금: 두 요청이 같은 도전을 동시에 바꾸면 나중에 저장하는 쪽이 실패한다 (409) */
    @Version
    private int version;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 따라 하기 시작: 루틴 전체(FULL)를 시작일부터 루틴 기간만큼 한다 */
    public static Trial follow(Long userId, Routine routine, LocalDate startDate, int workDays, LocalDateTime now) {
        Trial trial = new Trial();
        trial.userId = userId;
        trial.routineId = routine.getId();
        trial.routineOwnerId = routine.getOwner().getId();
        trial.mode = TrialMode.FOLLOW;
        trial.scope = TrialScope.FULL;
        trial.category = routine.getCategory();
        trial.routineTitle = routine.getTitle();
        trial.durationDays = routine.getDurationDays();
        trial.startDate = startDate;
        trial.endDate = startDate.plusDays(routine.getDurationDays() - 1L);
        trial.workDays = workDays;
        trial.doneDays = 0;
        trial.status = TrialStatus.ACTIVE;
        trial.activeKey = activeKey(userId, routine.getId());
        trial.createdAt = now;
        return trial;
    }

    /**
     * 교환 도전 (M4-2): 상대 루틴을 1일차부터 교환 기간만큼 한다.
     * 교환 기간이 루틴 기간과 같으면 루틴 전체(FULL, 완주로 인정), 짧으면 체험(TASTE)
     */
    public static Trial forSwap(Long userId, Routine routine, Long swapId, LocalDate startDate, int swapDays,
                                int workDays, LocalDateTime now) {
        Trial trial = new Trial();
        trial.userId = userId;
        trial.routineId = routine.getId();
        trial.routineOwnerId = routine.getOwner().getId();
        trial.swapId = swapId;
        trial.mode = TrialMode.SWAP;
        trial.scope = swapDays == routine.getDurationDays() ? TrialScope.FULL : TrialScope.TASTE;
        trial.category = routine.getCategory();
        trial.routineTitle = routine.getTitle();
        trial.durationDays = swapDays;
        trial.startDate = startDate;
        trial.endDate = startDate.plusDays(swapDays - 1L);
        trial.workDays = workDays;
        trial.doneDays = 0;
        trial.status = TrialStatus.ACTIVE;
        trial.activeKey = activeKey(userId, routine.getId());
        trial.createdAt = now;
        return trial;
    }

    /** 같은 루틴을 동시에 두 번 도전하지 못하게 하는 키 */
    public static String activeKey(Long userId, Long routineId) {
        return userId + ":" + routineId;
    }

    // ───────────── 날짜로 계산하는 값 (저장하지 않음) ─────────────

    /** 그 날짜가 몇 일차인지. 시작일 전이면 0 이하, 마지막 일차 뒤면 기간보다 큰 수 */
    public int dayNoOn(LocalDate date) {
        return (int) ChronoUnit.DAYS.between(startDate, date) + 1;
    }

    public LocalDate dateOf(int dayNo) {
        return startDate.plusDays(dayNo - 1L);
    }

    /**
     * 오늘 기준 상태. DB에는 아직 ACTIVE여도 마지막 일차의 날짜가 지났으면 이미 끝난(COMPLETED) 것으로 본다.
     * 매일 정리 작업이 없어도 화면·규칙 검사가 틀리지 않게 하는 장치 (design.md 5-1)
     */
    public TrialStatus statusOn(LocalDate today) {
        if (status == TrialStatus.ACTIVE && endDate.isBefore(today)) {
            return TrialStatus.COMPLETED;
        }
        return status;
    }

    /** 시작일 전인지 (화면의 "예정") */
    public boolean isBeforeStart(LocalDate today) {
        return today.isBefore(startDate);
    }

    /** 달성률(%) = 완료 일차 ÷ 할 일이 있는 일차, 내림 */
    public int achievementRate() {
        return TrialRules.percent(doneDays, workDays);
    }

    public boolean isOwnedBy(Long userId) {
        return this.userId.equals(userId);
    }

    /**
     * 내 루틴 하기인지: 루틴을 만든 사람이 자기 루틴을 하는 도전 (12-5).
     * 이런 도전은 공개 숫자(완주율·달성률·칭호 …)에 넣지 않고 후기·하트도 받지 않는다
     */
    public boolean isOwnRoutine() {
        return userId.equals(routineOwnerId);
    }

    // ───────────── 상태 변경 ─────────────

    /**
     * 끝 처리: 진행 중인데 마지막 일차의 날짜가 지났으면 완주(COMPLETED)로 저장한다.
     * 끝난 시각은 마지막 일차가 끝난 순간(다음 날 0시)으로 남긴다. 바뀌었으면 true
     */
    public boolean settleIfOver(LocalDate today) {
        if (statusOn(today) == status) {
            return false;
        }
        finish(TrialStatus.COMPLETED, endDate.plusDays(1).atStartOfDay());
        return true;
    }

    /**
     * 일차 완료 반영: 완료 일차 수 +1. 마지막 일차를 완료하면 바로 완주(COMPLETED).
     * "오늘 일차인지, 70% 체크했는지" 같은 검사는 서비스가 먼저 끝낸 뒤 부른다.
     */
    public void completeDay(int dayNo, LocalDateTime now) {
        requireActive();
        doneDays++;
        if (dayNo == durationDays) {
            finish(TrialStatus.COMPLETED, now);
        }
    }

    /** 그만두기: 시작 전이면 취소(CANCELED), 시작 후면 중도 포기(QUIT) */
    public void quit(LocalDate today, LocalDateTime now) {
        requireActive();
        if (isBeforeStart(today)) {
            if (mode == TrialMode.SWAP) {
                // 교환 도전은 두 사람이 짝이라서, 시작 전에는 교환 자체를 취소해야 한다 (M4)
                throw new ApiException(ErrorCode.STATE_CONFLICT, "교환 도전은 시작 전에 교환 취소로 그만둘 수 있습니다.");
            }
            finish(TrialStatus.CANCELED, now);
        } else {
            finish(TrialStatus.QUIT, now);
        }
    }

    /** 시작 전 교환 확정 취소로 함께 취소된다 (M4-2). 교환 도전은 혼자 시작 전 취소를 할 수 없다(위 quit) */
    public void cancelBySwap(LocalDateTime now) {
        requireActive();
        finish(TrialStatus.CANCELED, now);
    }

    private void requireActive() {
        if (status != TrialStatus.ACTIVE) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "이미 끝난 도전입니다.");
        }
    }

    /** 끝난 상태로 바꾸고, 같은 루틴에 다시 도전할 수 있게 active_key를 비운다 */
    private void finish(TrialStatus endStatus, LocalDateTime endedAt) {
        this.status = endStatus;
        this.activeKey = null;
        this.endedAt = endedAt;
    }
}
