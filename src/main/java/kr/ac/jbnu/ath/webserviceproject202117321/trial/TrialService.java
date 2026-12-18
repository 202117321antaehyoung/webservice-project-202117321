package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.review.ReviewService;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Routine;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineItemRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.ScheduleType;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.dto.DayStatResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialDayRepository.DayRecord;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialItemRepository.DayCount;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialItemRepository.ItemRecord;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.CheckResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.MyTrialsResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.TrialDetailResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.TrialSummaryResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 따라 하기: 시작·할 일 체크·일차 완료·그만두기·조회 (design.md 6장 "도전").
 * 검사 순서: (인터셉터가 로그인 확인) → 대상이 있는지 → 소유권(본인인지) → 상태·날짜 조건 → 저장
 *
 * <p>날짜가 지나 사실상 끝난 도전(ACTIVE인데 마지막 일차의 날짜가 지남)은 조회할 때 날짜로 계산해 완주로 보여 주고,
 * DB에는 그 도전이나 그 사람의 다음 변경 요청 때 COMPLETED로 저장한다(끝 처리).
 * 요청이 실패하면 끝 처리도 함께 되돌려지지만, 상태를 항상 날짜로 계산하므로 결과는 같다.
 *
 * <p>잠금 순서는 항상 사용자 행 → 루틴 행 → 도전 행이다 (서로 반대 순서로 기다리며 멈추는 일을 막음).
 */
@Service
@RequiredArgsConstructor
public class TrialService {

    private final TrialRepository trialRepository;
    private final TrialDayRepository trialDayRepository;
    private final TrialItemRepository trialItemRepository;
    private final RoutineRepository routineRepository;
    private final RoutineItemRepository routineItemRepository;
    private final UserRepository userRepository;
    private final StatsService statsService;
    private final ReviewService reviewService;
    private final Clock clock;

    // ───────────── 시작 ─────────────

    /**
     * 따라 하기 시작. 도전 1행 + 일차 기록(할 일이 있는 일차마다 1행) + 체크리스트 스냅샷을 한 트랜잭션으로 저장한다.
     * 중간에 실패하면 모두 되돌려져서 "체크리스트 없는 도전"이 남지 않는다.
     */
    @Transactional
    public TrialDetailResponse start(AuthUser user, Long routineId, LocalDate startDate) {
        LocalDateTime now = now();
        LocalDate today = now.toLocalDate();

        // ① 내 사용자 행부터 잠근다 (반드시 이 트랜잭션의 첫 SQL).
        //    같은 사람의 시작 요청이 동시에 와도 여기서 한 줄로 서므로, 아래에서 센 "진행 중 도전 수"가 틀리지 않는다.
        //    (MySQL은 트랜잭션의 첫 일반 조회 때 읽기 기준 시점을 정한다 → 잠금을 얻은 뒤에 세야 앞 요청이 저장한 도전까지 보인다)
        userRepository.findByIdForUpdate(user.id())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다."));

        // ② 대상 루틴: 없거나 삭제됐으면 404
        Routine routine = routineRepository.findByIdForShare(routineId)
                .filter(r -> r.getStatus() != RoutineStatus.DELETED)
                .orElseThrow(TrialService::routineNotFound);
        if (routine.isOwnedBy(user.id())) {
            // 내 루틴 하기 (12-5): 비공개 루틴도 할 수 있다 (나만 쓰는 플래너). 관리자가 숨긴 루틴만 막는다.
            // 이 도전은 공개 숫자(완주율·달성률·칭호 …)에 들어가지 않으므로 혼자 숫자를 올릴 수 없다 (StatsRepository)
            if (routine.getStatus() == RoutineStatus.HIDDEN) {
                throw new ApiException(ErrorCode.STATE_CONFLICT, "관리자가 숨긴 루틴은 시작할 수 없습니다.");
            }
        } else if (routine.getStatus() != RoutineStatus.PUBLIC) {
            throw routineNotFound(); // 남의 비공개·숨김 루틴은 있다는 것도 알려 주지 않는다
        }

        // ③ 시작일: 오늘 ~ 7일 후
        LocalDate lastStartDate = today.plusDays(TrialRules.MAX_START_AFTER_DAYS);
        if (startDate.isBefore(today) || startDate.isAfter(lastStartDate)) {
            throw new ApiException(ErrorCode.DATE_NOT_ALLOWED,
                    "시작일은 오늘(" + today + ")부터 " + TrialRules.MAX_START_AFTER_DAYS + "일 후(" + lastStartDate
                            + ")까지 고를 수 있습니다.");
        }
        //    요일 루틴은 월요일에만 시작 (월~일에 맞춰 적은 할 일이 실제 요일과 맞도록, 12-4).
        //    오늘 ~ 7일 후는 8일이라 그 안에 월요일이 꼭 있다
        if (!routine.getScheduleType().canStartOn(startDate)) {
            throw new ApiException(ErrorCode.DATE_NOT_ALLOWED, "요일 루틴은 월요일에만 시작할 수 있습니다. (가장 가까운 월요일: "
                    + ScheduleType.firstMondayFrom(today) + ")");
        }

        // ④ 날짜가 지나 사실상 끝난 내 도전을 먼저 완주로 저장한다 → 그 자리는 개수에서 빠지고 같은 루틴도 다시 시작할 수 있다
        settleOverdue(user.id(), today);

        // ⑤ 같은 루틴은 한 번에 하나만 (최종 방어선: active_key 유니크 제약)
        if (trialRepository.existsByUserIdAndRoutineIdAndStatus(user.id(), routine.getId(), TrialStatus.ACTIVE)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "이미 이 루틴에 도전하고 있습니다. 진행 중인 도전이 끝나면 다시 시작할 수 있습니다.");
        }
        // ⑥ 동시 도전은 10개까지 (예정인 도전도 셈)
        long activeCount = trialRepository.countByUserIdAndStatus(user.id(), TrialStatus.ACTIVE);
        if (activeCount >= TrialRules.MAX_ACTIVE_TRIALS) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "동시에 진행할 수 있는 도전은 " + TrialRules.MAX_ACTIVE_TRIALS
                    + "개까지입니다. 진행 중인 도전을 끝내거나 그만둔 뒤에 시작해 주세요.");
        }

        // ⑦ 저장: 도전 1행 → 일차 기록 → 체크리스트(루틴 할 일 복사)
        List<Integer> workDayNos = routineItemRepository.findWorkDayNos(routine.getId(), routine.getDurationDays());
        Trial trial = trialRepository.save(Trial.follow(user.id(), routine, startDate, workDayNos.size(), now));
        trialDayRepository.insertAll(trial.getId(), startDate, workDayNos);
        trialItemRepository.copyFromRoutine(trial.getId(), routine.getId(), routine.getDurationDays());

        return detailOf(trial, today);
    }

    // ───────────── 체크·일차 완료·그만두기 ─────────────

    /** 할 일 체크·해제. 오늘 일차의 할 일만, 오늘 일차를 완료하기 전에만 바꿀 수 있다 */
    @Transactional
    public CheckResponse check(Long trialId, Long itemId, AuthUser user, boolean checked) {
        LocalDateTime now = now();
        LocalDate today = now.toLocalDate();
        Trial trial = lockOwnTrial(trialId, user);
        int todayDayNo = requireInProgress(trial, today);

        ItemRecord item = trialItemRepository.find(trial.getId(), itemId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "할 일을 찾을 수 없습니다."));
        if (item.dayNo() != todayDayNo) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "오늘(" + todayDayNo + "일차) 할 일만 체크할 수 있습니다. 이 할 일은 " + item.dayNo() + "일차입니다.");
        }
        boolean dayDone = trialDayRepository.find(trial.getId(), todayDayNo).map(DayRecord::done).orElse(false);
        if (dayDone) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "오늘 일차는 이미 완료해서 체크를 바꿀 수 없습니다.");
        }

        trialItemRepository.updateChecked(item.id(), checked, now);

        DayCount count = trialItemRepository.countDay(trial.getId(), todayDayNo);
        int required = TrialRules.requiredChecks(count.total());
        return new CheckResponse(item.id(), todayDayNo, checked, count.checked(), count.total(), required,
                count.checked() >= required);
    }

    /**
     * 일차 완료. 요청한 일차가 오늘 일차이고, 쉬는 날이 아니고, 아직 완료 전이고, 할 일의 70% 이상(올림)을 체크했어야 한다.
     * 일차 기록 완료 표시와 도전의 완료 일차 수 +1은 한 트랜잭션이라 둘 중 하나만 저장되는 일이 없다.
     */
    @Transactional
    public TrialSummaryResponse completeDay(Long trialId, int dayNo, AuthUser user) {
        LocalDateTime now = now();
        LocalDate today = now.toLocalDate();
        Trial trial = lockOwnTrial(trialId, user);
        int todayDayNo = requireInProgress(trial, today);

        // 요청에 일차 번호를 넣게 해서, 자정 직전에 연 화면으로 다음 날 누르는 실수도 막는다
        if (dayNo < todayDayNo) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "지난 일차는 완료할 수 없습니다. 오늘은 " + todayDayNo + "일차입니다.");
        }
        if (dayNo > todayDayNo) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    dayNo + "일차는 아직 오지 않았습니다. 오늘은 " + todayDayNo + "일차입니다.");
        }
        DayRecord day = trialDayRepository.find(trial.getId(), dayNo)
                .orElseThrow(() -> new ApiException(ErrorCode.STATE_CONFLICT, "오늘은 쉬는 날이라 완료할 할 일이 없습니다."));
        if (day.done()) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "오늘 일차는 이미 완료했습니다.");
        }

        // 70% 이상(올림) 체크했는지: (전체 × 7 + 9) / 10개 이상
        DayCount count = trialItemRepository.countDay(trial.getId(), dayNo);
        int required = TrialRules.requiredChecks(count.total());
        if (count.checked() < required) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "할 일의 70% 이상을 체크해야 완료할 수 있습니다. ("
                    + count.total() + "개 중 " + required + "개 이상, 지금 " + count.checked() + "개)");
        }

        // 저장 ①: 일차 기록을 완료로 (아직 완료 전인 행만 바뀜 → 0행이면 이미 완료된 것)
        if (trialDayRepository.markDone(trial.getId(), dayNo, now) == 0) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "오늘 일차는 이미 완료했습니다.");
        }
        // 저장 ②: 완료 일차 수 +1, 마지막 일차면 완주 (트랜잭션이 끝날 때 UPDATE, version으로 동시 변경 확인)
        trial.completeDay(dayNo, now);

        return TrialSummaryResponse.of(trial, today, true);
    }

    /** 그만두기. 시작 전이면 취소(통계에 안 들어감), 시작 후면 중도 포기(통계에 들어감) */
    @Transactional
    public TrialSummaryResponse quit(Long trialId, AuthUser user) {
        LocalDateTime now = now();
        LocalDate today = now.toLocalDate();
        Trial trial = lockOwnTrial(trialId, user);

        trial.settleIfOver(today);
        if (trial.getStatus() != TrialStatus.ACTIVE) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "이미 끝난 도전입니다.");
        }
        trial.quit(today, now);
        return TrialSummaryResponse.of(trial, today, null);
    }

    // ───────────── 조회 ─────────────

    /** 내 도전 목록: 진행 중 → 예정 → 끝난 것 순서. 조회만 하고 DB는 바꾸지 않는다 */
    @Transactional(readOnly = true)
    public MyTrialsResponse myTrials(AuthUser user) {
        LocalDate today = today();
        List<Trial> trials = trialRepository.findByUserIdOrderByCreatedAtDescIdDesc(user.id());

        List<Long> activeIds = trials.stream()
                .filter(trial -> trial.statusOn(today) == TrialStatus.ACTIVE)
                .map(Trial::getId)
                .toList();
        // 진행 중인 도전들의 "오늘 일차 완료 여부"를 쿼리 한 번으로
        Map<Long, Boolean> doneToday = trialDayRepository.findDoneOn(activeIds, today);

        List<TrialSummaryResponse> items = trials.stream()
                .map(trial -> TrialSummaryResponse.of(trial, today, doneToday.get(trial.getId())))
                .sorted(MY_TRIALS_ORDER)
                .toList();
        return new MyTrialsResponse(activeIds.size(), TrialRules.MAX_ACTIVE_TRIALS, items);
    }

    /** 도전 상세 (본인만) */
    @Transactional(readOnly = true)
    public TrialDetailResponse detail(Long trialId, AuthUser user) {
        Trial trial = trialRepository.findById(trialId).orElseThrow(TrialService::trialNotFound);
        requireOwner(trial, user);
        return detailOf(trial, today());
    }

    // ───────────── 공통 ─────────────

    /** 도전 행을 잠그고 읽는다 → 없으면 404, 남의 도전이면 403 */
    private Trial lockOwnTrial(Long trialId, AuthUser user) {
        Trial trial = trialRepository.findByIdForUpdate(trialId).orElseThrow(TrialService::trialNotFound);
        requireOwner(trial, user);
        return trial;
    }

    /** 소유권 검사: 도전하는 본인이 아니면 403. 화면에서 버튼을 숨겨도 서버가 다시 확인한다 */
    private static void requireOwner(Trial trial, AuthUser user) {
        if (!trial.isOwnedBy(user.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "내 도전만 보거나 체크·완료·그만두기를 할 수 있습니다.");
        }
    }

    /** 진행 중(시작일 ~ 마지막 일차)인지 확인하고 오늘 일차 번호를 돌려준다. 날짜가 지났으면 먼저 끝 처리 */
    private static int requireInProgress(Trial trial, LocalDate today) {
        trial.settleIfOver(today);
        if (trial.getStatus() != TrialStatus.ACTIVE) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "이미 끝난 도전입니다.");
        }
        if (trial.isBeforeStart(today)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "아직 시작 전인 도전입니다. 시작일(" + trial.getStartDate() + ")부터 할 수 있습니다.");
        }
        return trial.dayNoOn(today);
    }

    // ───────────── 교환 (M4-2, SwapService가 부름) ─────────────

    /**
     * 교환 도전 1건 시작: 도전 + 일차 기록 + 상대 루틴의 앞 N일 체크리스트 스냅샷.
     * 잠금(두 사용자 → 교환 → 루틴)과 조건 검사(동시 10개, 같은 루틴 1개)는 부르는 쪽이 먼저 끝낸다.
     * 부르는 쪽 트랜잭션에 함께 묶여서, 두 번째 도전에서 실패하면 첫 번째 도전과 교환 수락까지 모두 되돌려진다.
     */
    public Trial startSwapTrial(Long userId, Routine routine, Long swapId, LocalDate startDate, int swapDays,
                                LocalDateTime now) {
        List<Integer> workDayNos = routineItemRepository.findWorkDayNos(routine.getId(), swapDays); // 앞 N일 중 할 일이 있는 일차
        Trial trial = trialRepository.save(Trial.forSwap(userId, routine, swapId, startDate, swapDays,
                workDayNos.size(), now));
        trialDayRepository.insertAll(trial.getId(), startDate, workDayNos);
        trialItemRepository.copyFromRoutine(trial.getId(), routine.getId(), swapDays); // 1~N일차만 복사
        return trial;
    }

    /** 끝 처리: DB에는 ACTIVE인데 마지막 일차의 날짜가 지난 그 사람의 도전을 COMPLETED로 바꾼다 (교환 수락도 부름) */
    public void settleOverdue(Long userId, LocalDate today) {
        List<Trial> overdue = trialRepository.findByUserIdAndStatusAndEndDateBefore(userId, TrialStatus.ACTIVE, today);
        overdue.forEach(trial -> trial.settleIfOver(today));
        if (!overdue.isEmpty()) {
            // active_key를 비운 것을 바로 DB에 반영한다 → 같은 루틴의 새 도전을 저장할 때 유니크 제약에 걸리지 않음
            trialRepository.flush();
        }
    }

    /**
     * 상세 응답: 일차별 체크리스트 + 오늘 일차의 전체 달성률(진행 중이고 할 일이 있는 날만) + 후기 상태.
     * 오늘 일차 전체 달성률은 이 루틴의 오늘 일차를 맞은 사람들(나 포함) 중 완료한 사람의 비율이다.
     * 내 루틴 하기는 공개 숫자에서 빠지므로, 그 도전에는 "따라 하는 다른 사람들"의 비율이 나간다 (12-5)
     */
    private TrialDetailResponse detailOf(Trial trial, LocalDate today) {
        List<DayRecord> records = trialDayRepository.findAll(trial.getId());

        DayStatResponse todayStat = null;
        boolean inProgress = trial.statusOn(today) == TrialStatus.ACTIVE && !trial.isBeforeStart(today);
        if (inProgress) {
            int todayDayNo = trial.dayNoOn(today);
            boolean workDay = records.stream().anyMatch(record -> record.dayNo() == todayDayNo); // 쉬는 날은 기록 행이 없음
            if (workDay) {
                todayStat = DayStatResponse.from(statsService.dayStat(trial.getRoutineId(), todayDayNo));
            }
        }

        return TrialDetailResponse.of(trial, today, records, trialItemRepository.findAll(trial.getId()),
                todayStat, reviewService.statusOf(trial, today));
    }

    /** 진행 중(오늘 일차 있음) → 예정 → 끝난 것. 진행 중·예정은 시작일이 빠른 순, 끝난 것은 최근에 끝난 순 */
    private static final Comparator<TrialSummaryResponse> MY_TRIALS_ORDER = Comparator
            .comparingInt(TrialService::group)
            .thenComparing((a, b) -> group(a) == 2
                    ? b.endedAt().compareTo(a.endedAt())
                    : a.startDate().compareTo(b.startDate()))
            .thenComparing(TrialSummaryResponse::id, Comparator.reverseOrder());

    private static int group(TrialSummaryResponse trial) {
        if (trial.status() != TrialStatus.ACTIVE) {
            return 2;
        }
        return trial.upcoming() ? 1 : 0;
    }

    private static ApiException routineNotFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "루틴을 찾을 수 없습니다.");
    }

    private static ApiException trialNotFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "도전을 찾을 수 없습니다.");
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
