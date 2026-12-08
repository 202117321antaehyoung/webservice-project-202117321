package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.Trial;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialStatus;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * swaps 테이블 (Flyway V6__create_swaps.sql). 교환 한 건 = 두 사람이 같은 날부터 N일 동안 서로의 루틴을 1일차부터 해 본다.
 *
 * <p>신청자 루틴은 상대(partner)가, 상대 루틴은 신청자가 해 본다. 수락하면 도전 2건이 생기고 trials.swap_id가 이 교환을 가리킨다.
 *
 * <p>만료(EXPIRED)·종료(ENDED)는 날짜와 두 도전의 상태로 계산한다({@link #statusOn}). DB에는 그 두 사람의
 * 다음 교환 신청 때 저장한다({@link #settle}). 도전 쪽 처리(일차 완료·그만두기)가 교환을 몰라도 되게 하려는 것 (design.md 5-2)
 *
 * <p>"누가 이 행동을 할 수 있는지"(권한)와 상태 검사는 서비스가 먼저 하고, 여기서는 상태만 바꾼다.
 */
@Entity
@Table(name = "swaps")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Swap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private SwapType type;

    @Column(name = "requester_id", nullable = false)
    private Long requesterId;

    @Column(name = "partner_id", nullable = false)
    private Long partnerId;

    /** 신청자가 내놓은 루틴 (상대가 해 본다) */
    @Column(name = "requester_routine_id", nullable = false)
    private Long requesterRoutineId;

    /** 상대가 내놓은 루틴 (신청자가 해 본다) */
    @Column(name = "partner_routine_id", nullable = false)
    private Long partnerRoutineId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Category category;

    /** 교환 기간 1·3·7일 = 각자 하는 일수 */
    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private SwapStatus status;

    /** 진행 중(REQUESTED·ACCEPTED)일 때만 "작은ID:큰ID", 끝나면 null. 같은 두 사람의 교환 2개를 DB가 막는다 */
    @Column(name = "active_key", length = 41)
    private String activeKey;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 상대가 수락·거절한 시각 */
    @Column(name = "responded_at")
    private LocalDateTime respondedAt;

    /** 친구 교환 신청 */
    public static Swap friendRequest(Long requesterId, Long requesterRoutineId, Long partnerId, Long partnerRoutineId,
                                     Category category, int durationDays, LocalDate startDate, LocalDateTime now) {
        Swap swap = new Swap();
        swap.type = SwapType.FRIEND;
        swap.requesterId = requesterId;
        swap.requesterRoutineId = requesterRoutineId;
        swap.partnerId = partnerId;
        swap.partnerRoutineId = partnerRoutineId;
        swap.category = category;
        swap.durationDays = durationDays;
        swap.startDate = startDate;
        swap.status = SwapStatus.REQUESTED;
        swap.activeKey = pairKey(requesterId, partnerId);
        swap.createdAt = now;
        return swap;
    }

    /** 두 사람 사이에 진행 중인 교환을 하나로 막는 키. 누가 신청했든 같은 값이 되게 작은 번호를 앞에 */
    public static String pairKey(Long a, Long b) {
        return Math.min(a, b) + ":" + Math.max(a, b);
    }

    // ───────────── 누구의 것인지 ─────────────

    public boolean isRequester(Long userId) {
        return requesterId.equals(userId);
    }

    public Long otherOf(Long userId) {
        return isRequester(userId) ? partnerId : requesterId;
    }

    /** 그 사람이 내놓은 루틴 */
    public Long routineOf(Long userId) {
        return isRequester(userId) ? requesterRoutineId : partnerRoutineId;
    }

    /** 그 사람이 해 보는 루틴 (= 상대가 내놓은 루틴) */
    public Long routineToTryBy(Long userId) {
        return isRequester(userId) ? partnerRoutineId : requesterRoutineId;
    }

    // ───────────── 날짜로 계산하는 상태 (저장하지 않음) ─────────────

    /**
     * 오늘 기준 상태.
     * REQUESTED인데 시작일이 됐으면 EXPIRED, ACCEPTED인데 두 도전이 모두 끝났으면(날짜로 끝난 것 포함) ENDED.
     *
     * @param trials 이 교환의 도전들 (ACCEPTED가 아니면 빈 목록이어도 됨)
     */
    public SwapStatus statusOn(LocalDate today, List<Trial> trials) {
        if (status == SwapStatus.REQUESTED && !today.isBefore(startDate)) {
            return SwapStatus.EXPIRED;
        }
        if (status == SwapStatus.ACCEPTED && trials.size() == 2
                && trials.stream().allMatch(trial -> trial.statusOn(today) != TrialStatus.ACTIVE)) {
            return SwapStatus.ENDED;
        }
        return status;
    }

    /** 시작일 전인지 (확정 취소는 시작일 전까지만) */
    public boolean isBeforeStart(LocalDate today) {
        return today.isBefore(startDate);
    }

    // ───────────── 상태 변경 ─────────────

    /** 계산한 상태(만료·종료)를 DB에 저장한다. 바뀌었으면 true → 두 사람이 다시 교환할 수 있게 active_key를 비운다 */
    public boolean settle(LocalDate today, List<Trial> trials) {
        SwapStatus current = statusOn(today, trials);
        if (current == status) {
            return false;
        }
        close(current);
        return true;
    }

    public void accept(LocalDateTime now) {
        this.status = SwapStatus.ACCEPTED;
        this.respondedAt = now;
    }

    public void reject(LocalDateTime now) {
        this.respondedAt = now;
        close(SwapStatus.REJECTED);
    }

    /** 신청 취소(REQUESTED) 또는 시작 전 확정 취소(ACCEPTED). 확정 취소의 도전 2건은 서비스가 함께 취소한다 */
    public void cancel() {
        close(SwapStatus.CANCELED);
    }

    /** 끝난 상태로 바꾸고 active_key를 비운다 (NULL은 유니크 제약에 걸리지 않음) */
    private void close(SwapStatus endStatus) {
        this.status = endStatus;
        this.activeKey = null;
    }
}
