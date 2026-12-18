package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * routines 테이블 (Flyway V2__create_routines.sql).
 * 일차별 할 일(routine_items)은 개수가 많아서(최대 365일 × 15개) 엔티티로 두지 않고
 * RoutineItemRepository가 SQL로 한꺼번에 저장·조회한다.
 */
@Entity
@Table(name = "routines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Routine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 작성자. 필요할 때만 DB에서 읽는다(LAZY) */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(nullable = false, length = 40)
    private String title;

    /** 설명·꿀팁 (선택, 빈 문자열 가능). 이름이 곧 목표라서 따로 목표 칸은 없다 (12/8 V7에서 goal 삭제) */
    @Column(nullable = false, length = 200)
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Category category;

    /** 기간 방식: 일수로(DAYS) / 요일로(WEEK, 월~일). 도전 기록이 생기면 바꿀 수 없다 (12-4) */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "schedule_type", nullable = false, length = 10)
    private ScheduleType scheduleType;

    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    /** 사이클 길이(일). 할 일은 일차별로 펼쳐 저장하고, 이 값은 작성 화면이 다시 고칠 때 사이클을 되살리는 데 쓴다 */
    @Column(name = "cycle_days", nullable = false)
    private int cycleDays;

    /**
     * 하루 시간(분): 입력받지 않고 적어 둔 할 일 시간으로 계산한 값 (RoutineDraft.averageDailyMinutes). 목록 거르기에 쓴다.
     * 걸리는 시간은 선택이라, 시간을 하나도 안 적은 루틴은 null (12-5)
     */
    @Column(name = "daily_minutes")
    private Integer dailyMinutes;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private RoutineStatus status;

    /** 하트 수. 후기·하트 단계(M3-3)에서 UPDATE 한 문장으로 +1 한다 */
    @Column(name = "heart_count", nullable = false)
    private int heartCount;

    @Column(name = "hidden_reason", length = 200)
    private String hiddenReason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** 새 루틴. 처음에는 공개(PUBLIC) 상태다 (design.md 5-5 "작성 → PUBLIC") */
    public static Routine create(User owner, RoutineDraft draft, LocalDateTime now) {
        Routine routine = new Routine();
        routine.owner = owner;
        routine.status = RoutineStatus.PUBLIC;
        routine.heartCount = 0;
        routine.createdAt = now;
        routine.apply(draft, now);
        return routine;
    }

    /** 내용 수정 (일차별 할 일은 서비스가 따로 교체한다) */
    public void update(RoutineDraft draft, LocalDateTime now) {
        apply(draft, now);
    }

    public void changeVisibility(RoutineStatus visibility, LocalDateTime now) {
        this.status = visibility;
        this.updatedAt = now;
    }

    /**
     * 비활성화(DELETED). 도전 기록이 이 루틴을 가리키고 있어서 행을 지우지 않고 아무도 볼 수 없게만 한다.
     * 이미 시작한 도전은 스냅샷으로 끝까지 할 수 있다 (design.md 5-5)
     */
    public void markDeleted(LocalDateTime now) {
        this.status = RoutineStatus.DELETED;
        this.updatedAt = now;
    }

    public boolean isOwnedBy(Long userId) {
        // owner는 LAZY 프록시지만 getId()는 DB를 다시 읽지 않는다
        return owner.getId().equals(userId);
    }

    private void apply(RoutineDraft draft, LocalDateTime now) {
        this.title = draft.title();
        this.description = draft.description();
        this.category = draft.category();
        this.scheduleType = draft.scheduleType();
        this.durationDays = draft.durationDays();
        this.cycleDays = draft.cycleDays();
        this.dailyMinutes = draft.dailyMinutes();
        this.updatedAt = now;
    }
}
