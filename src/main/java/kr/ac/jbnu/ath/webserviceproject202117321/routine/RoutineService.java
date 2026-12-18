package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineDraft.DayPlan;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.AuthorRecordResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.OwnerResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineDetailResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutinePageResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineSummaryResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.UserRoutinesResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.DayStat;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.EndedTrials;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.PublicRoutineQuery;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.RoutineStats;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsRules;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.Title;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.SwapRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 루틴 등록·조회·수정·삭제·공개 전환 (design.md 6장 "루틴").
 * 검사 순서: (인터셉터가 로그인 확인) → 대상이 있는지 → 소유권(작성자인지) → 상태 → 입력 규칙 → 저장
 * 목록·상세에는 통계(완주율·달성률·검증 배지 등)와 작성자 칭호를 붙인다 (M3-3, 계산은 StatsService).
 */
@Service
@RequiredArgsConstructor
public class RoutineService {

    static final int PAGE_SIZE = 20;

    /** 목록 정렬 기준: 새 루틴 / 누적 인기 / 이번 주 인기 */
    private static final Set<String> SORTS = Set.of("new", "total", "weekly");

    /** 내 루틴 목록에 보여 줄 상태 (삭제한 것만 뺌) */
    private static final EnumSet<RoutineStatus> MY_STATUSES =
            EnumSet.of(RoutineStatus.PUBLIC, RoutineStatus.PRIVATE, RoutineStatus.HIDDEN);

    private final RoutineRepository routineRepository;
    private final RoutineItemRepository routineItemRepository;
    private final UserRepository userRepository;
    private final TrialRepository trialRepository;
    private final SwapRepository swapRepository;
    private final StatsService statsService;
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

        return detailOf(routine, draft.days(), true);
    }

    /**
     * 수정. 작성자만, 숨김·삭제된 루틴은 불가. 일차별 할 일은 지우고 새로 넣는다(교체).
     * 도전 기록이 있으면 분야·기간·기간 방식(일수·요일)은 바꿀 수 없다 (통계·하트가 성격이 다른 루틴의 기록으로 섞이지 않게).
     * 사이클 길이와 할 일은 고칠 수 있다 (12-4).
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
        boolean shapeChanged = draft.category() != routine.getCategory()
                || draft.durationDays() != routine.getDurationDays()
                || draft.scheduleType() != routine.getScheduleType();
        // 잠금은 다른 사람의 도전 기록만 센다. 내 루틴 하기는 스냅샷이고 공개 숫자에 안 들어가서 섞일 일이 없다 (12-5)
        if (shapeChanged && trialRepository.existsByRoutineIdAndUserIdNot(routine.getId(), user.id())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "다른 사람의 도전 기록이 있는 루틴은 분야·기간·기간 방식(일수·요일)을 바꿀 수 없습니다. 이름·설명·사이클·할 일은 고칠 수 있습니다.");
        }

        routine.update(draft, now());
        routineItemRepository.deleteByRoutineId(routine.getId());
        routineItemRepository.insertAll(routine.getId(), draft.days());
        return detailOf(routine, draft.days(), true);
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
        return detailOf(routine, routineItemRepository.findDays(routine.getId(),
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
        // 도전 기록이나 교환 신청(M4-2)이 이 루틴을 가리키면 지우지 않고 DELETED로 남긴다 (지우면 FK가 깨짐)
        if (trialRepository.existsByRoutineId(routine.getId()) || swapRepository.existsByRoutineId(routine.getId())) {
            routine.markDeleted(now());
        } else {
            routineRepository.delete(routine);
        }
    }

    // ───────────── 조회 ─────────────

    /** 상세. 공개 루틴은 누구나, 비공개·숨김 루틴은 작성자만 (다른 사람에게는 없는 것처럼 404) */
    @Transactional(readOnly = true)
    public RoutineDetailResponse detail(Long routineId, AuthUser user) {
        Routine routine = findViewable(routineId, user);
        boolean mine = user != null && routine.isOwnedBy(user.id());
        List<DayPlan> days = routineItemRepository.findDays(routine.getId(), routine.getDurationDays());
        return detailOf(routine, days, mine);
    }

    /**
     * 공개 목록 (20개씩). sort: new = 새로 올린 순, total = 하트 많은 순, weekly = 최근 7일 하트 많은 순.
     * 인기 순은 하트 수가 같으면 검증된 루틴 → 달성률을 %로 보여 주는 루틴 → 달성률 높은 순 → 새로 올린 순.
     * 통계로 정렬해야 해서 순서는 SQL 한 번(StatsRepository)으로 정하고, 그 쪽의 루틴만 읽어 온다.
     */
    @Transactional(readOnly = true)
    public RoutinePageResponse list(String sort, Category category, Integer minDays, Integer maxDays,
                                    Integer maxMinutes, boolean verifiedOnly, int page) {
        if (!SORTS.contains(sort)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "정렬 기준은 new, total, weekly 중 하나여야 합니다.");
        }
        validateFilters(minDays, maxDays, maxMinutes, page);

        List<Long> ids = statsService.publicRoutineIds(new PublicRoutineQuery(sort,
                category == null ? null : category.name(), minDays, maxDays, maxMinutes, verifiedOnly,
                page, PAGE_SIZE));
        boolean hasNext = ids.size() > PAGE_SIZE; // 하나 더 읽어서 다음 쪽이 있는지 안다
        List<Long> pageIds = hasNext ? ids.subList(0, PAGE_SIZE) : ids;

        // 그 쪽의 루틴을 작성자와 함께 한 번에 읽고, SQL이 정한 순서대로 다시 놓는다
        Map<Long, Routine> byId = routineRepository.findWithOwnerByIdIn(pageIds).stream()
                .collect(Collectors.toMap(Routine::getId, Function.identity()));
        List<Routine> routines = pageIds.stream().map(byId::get).toList();
        return new RoutinePageResponse(summariesOf(routines), page, hasNext);
    }

    /** 내 루틴 전체 (비공개·숨김 포함, 삭제한 것은 뺌) */
    @Transactional(readOnly = true)
    public List<RoutineSummaryResponse> myRoutines(AuthUser user) {
        return summariesOf(routineRepository.findByOwner(user.id(), MY_STATUSES));
    }

    /** 사용자별 페이지: 그 사람(칭호·검증 여부) + 작성자 기록(자기 루틴들을 합친 끝난 도전) + 공개 루틴 */
    @Transactional(readOnly = true)
    public UserRoutinesResponse userRoutines(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다."));
        EndedTrials record = statsService.authorRecordOf(userId);
        OwnerResponse owner = OwnerResponse.of(user, statsService.titleOf(userId),
                record.verified(StatsRules.VERIFIED_AUTHOR_MIN));
        List<RoutineSummaryResponse> routines =
                summariesOf(routineRepository.findByOwner(userId, EnumSet.of(RoutineStatus.PUBLIC)));
        return new UserRoutinesResponse(owner, AuthorRecordResponse.from(record), routines);
    }

    /**
     * 볼 수 있는 루틴을 찾는다: 공개 루틴은 누구나, 비공개·숨김 루틴은 작성자만.
     * 없거나 삭제됐거나 볼 권한이 없으면 404 (비공개 루틴이 있다는 것도 알려 주지 않음). 후기 목록도 이 규칙을 쓴다
     */
    @Transactional(readOnly = true)
    public Routine findViewable(Long routineId, AuthUser viewer) {
        Routine routine = routineRepository.findById(routineId).orElseThrow(RoutineService::notFound);
        boolean mine = viewer != null && routine.isOwnedBy(viewer.id());
        if (routine.getStatus() == RoutineStatus.DELETED || routine.getStatus() != RoutineStatus.PUBLIC && !mine) {
            throw notFound();
        }
        return routine;
    }

    // ───────────── 응답 만들기 (통계 붙이기) ─────────────

    /**
     * 루틴 여러 개의 요약 + 통계 + 작성자(칭호·검증 여부).
     * 루틴이 20개여도 통계는 쿼리 몇 번(루틴별 묶어 세기 3번 + 작성자별 2번)으로 끝난다
     */
    private List<RoutineSummaryResponse> summariesOf(List<Routine> routines) {
        List<Long> ids = routines.stream().map(Routine::getId).toList();
        Map<Long, RoutineStats> stats = statsService.routineStats(ids);
        Map<Long, OwnerResponse> owners = ownersOf(routines.stream().map(Routine::getOwner).toList());
        List<RoutineSummaryResponse> result = new ArrayList<>(routines.size());
        for (Routine routine : routines) {
            result.add(RoutineSummaryResponse.of(routine, stats.get(routine.getId()),
                    owners.get(routine.getOwner().getId())));
        }
        return result;
    }

    /** 상세 + 통계 + 일차별 달성률(할 일이 있는 일차마다, 맞은 사람이 없으면 0명) */
    private RoutineDetailResponse detailOf(Routine routine, List<DayPlan> days, boolean mine) {
        Map<Integer, DayStat> statByDay = new HashMap<>();
        for (DayStat stat : statsService.dayStats(routine.getId())) {
            statByDay.put(stat.dayNo(), stat);
        }
        List<DayStat> dayStats = days.stream()
                .filter(day -> !day.rest())
                .map(day -> statByDay.getOrDefault(day.dayNo(), new DayStat(day.dayNo(), 0, 0)))
                .toList();

        RoutineStats stats = statsService.routineStats(routine.getId());
        OwnerResponse owner = ownersOf(List.of(routine.getOwner())).get(routine.getOwner().getId());
        // 작성자에게만: 도전 기록이 있으면 작성 화면이 분야·기간·기간 방식 칸을 잠근다 (수정 규칙은 update()가 다시 검사)
        boolean hasTrials = mine && trialRepository.existsByRoutineIdAndUserIdNot(routine.getId(), routine.getOwner().getId());
        return RoutineDetailResponse.of(routine, days, mine, hasTrials, stats, owner, dayStats);
    }

    /** 작성자들의 닉네임 + 칭호 + 검증 여부 (사람이 여러 명이어도 쿼리 2번) */
    private Map<Long, OwnerResponse> ownersOf(Collection<User> users) {
        Set<Long> ids = users.stream().map(User::getId).collect(Collectors.toSet());
        Map<Long, Title> titles = statsService.titles(ids);
        Map<Long, EndedTrials> records = statsService.authorRecords(ids);
        Map<Long, OwnerResponse> result = new HashMap<>();
        for (User user : users) {
            EndedTrials record = records.getOrDefault(user.getId(), EndedTrials.NONE);
            result.put(user.getId(), OwnerResponse.of(user, titles.get(user.getId()),
                    record.verified(StatsRules.VERIFIED_AUTHOR_MIN)));
        }
        return result;
    }

    // ───────────── 공통 검사 ─────────────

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
        // 하루 시간은 할 일 시간의 평균이라 1분부터 있을 수 있다 (12/8 전에는 입력값 5분 이상)
        if (maxMinutes != null && (maxMinutes < 1 || maxMinutes > RoutineDraft.MINUTES_PER_DAY)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "하루 시간은 1~1440분 사이로 골라 주세요.");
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
