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

    @Column(nullable = false, length = 200)
    private String description;

    @Column(nullable = false, length = 60)
    private String goal;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Category category;

    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    @Column(name = "daily_minutes", nullable = false)
    private int dailyMinutes;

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
        this.goal = draft.goal();
        this.category = draft.category();
        this.durationDays = draft.durationDays();
        this.dailyMinutes = draft.dailyMinutes();
        this.updatedAt = now;
    }
}
