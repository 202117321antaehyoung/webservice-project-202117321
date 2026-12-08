package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.DayPlan;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineDetailResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutinePageResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineSummaryResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 루틴 등록·조회·수정·삭제·공개 전환 (design.md 6장 "루틴").
 * 검사 순서: (인터셉터가 로그인 확인) → 대상이 있는지 → 소유권(작성자인지) → 상태 → 입력 규칙 → 저장
 */
@Service
@RequiredArgsConstructor
public class RoutineService {

    static final int PAGE_SIZE = 20;

    /** 내 루틴 목록에 보여 줄 상태 (삭제한 것만 뺌) */
    private static final EnumSet<RoutineStatus> MY_STATUSES =
            EnumSet.of(RoutineStatus.PUBLIC, RoutineStatus.PRIVATE, RoutineStatus.HIDDEN);

    private final RoutineRepository routineRepository;
    private final RoutineItemRepository routineItemRepository;
    private final UserRepository userRepository;
    private final TrialRepository trialRepository;
    private final Clock clock;

    // ───────────── 등록·수정·삭제 ─────────────

    /**
     * 등록. 루틴 한 행 + 할 일 여러 행을 한 트랜잭션으로 저장한다.
     * 할 일 저장 중에 실패하면 루틴 행까지 모두 되돌려져서 "할 일 없는 루틴"이 남지 않는다.
     */
    @Transactional
    public RoutineDetailResponse create(AuthUser user, RoutineRequest request) {
        RoutineDraft draft = RoutineDraft.from(request); // 일차·할 일 규칙 검사 (틀리면 400)

        User owner = userRepository.getReferenceById(user.id());
        Routine routine = routineRepository.save(Routine.create(owner, draft, now()));
        routineItemRepository.insertAll(routine.getId(), draft.days());

        return RoutineDetailResponse.of(routine, draft.days(), true);
    }

    /**
     * 수정. 작성자만, 숨김·삭제된 루틴은 불가. 일차별 할 일은 지우고 새로 넣는다(교체).
     * 도전 기록이 있으면 분야·기간은 바꿀 수 없다 (통계·하트가 성격이 다른 루틴의 기록으로 섞이지 않게).
     * 이미 시작한 도전은 체크리스트를 복사해 두었으므로(스냅샷) 수정의 영향을 받지 않는다.
     */
    @Transactional
    public RoutineDetailResponse update(Long routineId, AuthUser user, RoutineRequest request) {
        Routine routine = findForChange(routineId);
        requireOwner(routine, user);
        if (routine.getStatus() == RoutineStatus.HIDDEN) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "관리자가 숨긴 루틴은 고칠 수 없습니다.");
        }
        RoutineDraft draft = RoutineDraft.from(request);
        boolean categoryOrDurationChanged = draft.category() != routine.getCategory()
                || draft.durationDays() != routine.getDurationDays();
        if (categoryOrDurationChanged && trialRepository.existsByRoutineId(routine.getId())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "도전 기록이 있는 루틴은 분야와 기간을 바꿀 수 없습니다. 제목·설명·목표·할 일은 고칠 수 있습니다.");
        }

        routine.update(draft, now());
        routineItemRepository.deleteByRoutineId(routine.getId());
        routineItemRepository.insertAll(routine.getId(), draft.days());
        return RoutineDetailResponse.of(routine, draft.days(), true);
    }

    /** 공개·비공개 전환. PUBLIC ↔ PRIVATE만 가능 (숨김은 관리자 기능) */
    @Transactional
    public RoutineDetailResponse changeVisibility(Long routineId, AuthUser user, RoutineStatus visibility) {
        if (visibility != RoutineStatus.PUBLIC && visibility != RoutineStatus.PRIVATE) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "공개 여부는 PUBLIC 또는 PRIVATE만 고를 수 있습니다.");
        }
        Routine routine = findForChange(routineId);
        requireOwner(routine, user);
        if (routine.getStatus() == RoutineStatus.HIDDEN) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "관리자가 숨긴 루틴은 공개 여부를 바꿀 수 없습니다.");
        }
        routine.changeVisibility(visibility, now());
        return RoutineDetailResponse.of(routine, routineItemRepository.findDays(routine.getId(),
                routine.getDurationDays()), true);
    }

    /**
     * 삭제. 도전 기록이 없으면 실제로 지우고(할 일은 DB가 ON DELETE CASCADE로 함께 지움),
     * 있으면 행을 남기고 DELETED로 바꾼다 → 다른 사람의 도전 기록이 가리키는 루틴이 사라지지 않는다 (design.md 5-5).
     * 진행 중인 도전은 스냅샷으로 끝까지 할 수 있다.
     */
    @Transactional
    public void delete(Long routineId, AuthUser user) {
        Routine routine = findForChange(routineId);
        requireOwner(routine, user);
        if (trialRepository.existsByRoutineId(routine.getId())) {
            routine.markDeleted(now());
        } else {
            routineRepository.delete(routine);
        }
    }

    // ───────────── 조회 ─────────────

    /** 상세. 공개 루틴은 누구나, 비공개·숨김 루틴은 작성자만 (다른 사람에게는 없는 것처럼 404) */
    @Transactional(readOnly = true)
    public RoutineDetailResponse detail(Long routineId, AuthUser user) {
        Routine routine = findVisibleToOwner(routineId);
        boolean mine = user != null && routine.isOwnedBy(user.id());
        if (routine.getStatus() != RoutineStatus.PUBLIC && !mine) {
            throw notFound();
        }
        List<DayPlan> days = routineItemRepository.findDays(routine.getId(), routine.getDurationDays());
        return RoutineDetailResponse.of(routine, days, mine);
    }

    /** 공개 목록 (20개씩). sort: new = 새로 올린 순, total = 하트 많은 순 (이번 주 인기는 M3-3에서 추가) */
    @Transactional(readOnly = true)
    public RoutinePageResponse list(String sort, Category category, Integer minDays, Integer maxDays,
                                    Integer maxMinutes, int page) {
        validateFilters(minDays, maxDays, maxMinutes, page);
        Sort order = switch (sort) {
            case "new" -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            case "total" -> Sort.by(Sort.Order.desc("heartCount"), Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            default -> throw new ApiException(ErrorCode.VALIDATION_FAILED, "정렬 기준은 new 또는 total이어야 합니다.");
        };

        Slice<Routine> slice = routineRepository.search(RoutineStatus.PUBLIC, category, minDays, maxDays,
                maxMinutes, PageRequest.of(page, PAGE_SIZE, order));
        List<RoutineSummaryResponse> items = slice.getContent().stream().map(RoutineSummaryResponse::from).toList();
        return new RoutinePageResponse(items, page, slice.hasNext());
    }

    /** 내 루틴 전체 (비공개·숨김 포함, 삭제한 것은 뺌) */
    @Transactional(readOnly = true)
    public List<RoutineSummaryResponse> myRoutines(AuthUser user) {
        return routineRepository.findByOwner(user.id(), MY_STATUSES).stream()
                .map(RoutineSummaryResponse::from).toList();
    }

    /** 한 사용자의 공개 루틴 (작성자 기록은 M3-3에서 추가) */
    @Transactional(readOnly = true)
    public List<RoutineSummaryResponse> userRoutines(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다.");
        }
        return routineRepository.findByOwner(userId, EnumSet.of(RoutineStatus.PUBLIC)).stream()
                .map(RoutineSummaryResponse::from).toList();
    }

    // ───────────── 공통 검사 ─────────────

    /** 루틴을 찾는다. 없거나 삭제(DELETED)된 루틴은 404 */
    private Routine findVisibleToOwner(Long routineId) {
        Routine routine = routineRepository.findById(routineId).orElseThrow(RoutineService::notFound);
        if (routine.getStatus() == RoutineStatus.DELETED) {
            throw notFound();
        }
        return routine;
    }

    /**
     * 바꿀 루틴을 잠그고 찾는다 (SELECT … FOR UPDATE). 없거나 삭제된 루틴은 404.
     * 따라 하기 시작도 이 행을 읽기 잠금으로 읽으므로, "도전 기록이 있는지" 검사와 도전 저장이 서로 끼어들지 못한다.
     */
    private Routine findForChange(Long routineId) {
        Routine routine = routineRepository.findByIdForUpdate(routineId).orElseThrow(RoutineService::notFound);
        if (routine.getStatus() == RoutineStatus.DELETED) {
            throw notFound();
        }
        return routine;
    }

    /** 소유권 검사: 작성자가 아니면 403. 화면에서 버튼을 숨겨도 서버가 다시 확인한다 */
    private static void requireOwner(Routine routine, AuthUser user) {
        if (!routine.isOwnedBy(user.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "내가 만든 루틴만 고치거나 지울 수 있습니다.");
        }
    }

    private static void validateFilters(Integer minDays, Integer maxDays, Integer maxMinutes, int page) {
        if (minDays != null && (minDays < 1 || minDays > RoutineDraft.MAX_DAYS)
                || maxDays != null && (maxDays < 1 || maxDays > RoutineDraft.MAX_DAYS)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "기간 범위는 1~365일 사이로 골라 주세요.");
        }
        if (minDays != null && maxDays != null && minDays > maxDays) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "최소 기간이 최대 기간보다 길 수 없습니다.");
        }
        if (maxMinutes != null && (maxMinutes < 5 || maxMinutes > 1440)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "하루 시간은 5~1440분 사이로 골라 주세요.");
        }
        if (page < 0 || page > 10_000) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "쪽 번호가 올바르지 않습니다.");
        }
    }

    private static ApiException notFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "루틴을 찾을 수 없습니다.");
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
