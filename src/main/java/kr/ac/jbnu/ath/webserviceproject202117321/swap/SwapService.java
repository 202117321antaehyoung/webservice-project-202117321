package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.FriendService;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendUserResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.Routine;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.ScheduleType;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.Title;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapListResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapResponse.Direction;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapResponse.RoutineRef;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapResponse.TrialRef;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.Trial;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialRules;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialScope;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialService;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.TrialSummaryResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 친구 교환: 신청·수락·거절·취소·목록 (design.md 5-2, 6장 "교환").
 * 검사 순서: (인터셉터가 로그인 확인) → 대상이 있는지 → 권한(친구인지, 당사자인지, 받은 사람인지) → 입력 조건 → 상태 → 저장
 *
 * <p>잠금 순서: 두 사람의 사용자 행(번호가 작은 쪽부터) → 교환 행 → 두 루틴(번호 순, 읽기 잠금) → 도전.
 * 따라 하기 시작(사용자 → 루틴 → 도전)과 같은 순서라 서로 기다리며 멈추는 일(교착 상태)이 생기지 않는다 (design.md 7-2).
 *
 * <p>사용자 행 잠금은 항상 트랜잭션의 첫 SQL이다. MySQL은 트랜잭션의 첫 일반 조회 때 읽기 기준 시점을 정하므로,
 * 잠금을 얻은 뒤에 세야 다른 요청이 방금 저장한 도전까지 보여서 "동시 도전 10개"를 정확히 지킬 수 있다.
 * 그래서 신청은 상대 번호를 요청에 받고, 수락·거절·취소는 두 사람 번호를 트랜잭션 밖에서 먼저 읽는다.
 *
 * <p>만료·종료는 날짜와 두 도전의 상태로 계산해서 보여 주고, DB에는 그 두 사람의 다음 신청 때 저장한다.
 */
@Service
public class SwapService {

    private final SwapRepository swapRepository;
    private final TrialRepository trialRepository;
    private final TrialService trialService;
    private final RoutineRepository routineRepository;
    private final UserRepository userRepository;
    private final FriendService friendService;
    private final StatsService statsService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public SwapService(SwapRepository swapRepository, TrialRepository trialRepository, TrialService trialService,
                       RoutineRepository routineRepository, UserRepository userRepository, FriendService friendService,
                       StatsService statsService, PlatformTransactionManager transactionManager, Clock clock) {
        this.swapRepository = swapRepository;
        this.trialRepository = trialRepository;
        this.trialService = trialService;
        this.routineRepository = routineRepository;
        this.userRepository = userRepository;
        this.friendService = friendService;
        this.statsService = statsService;
        // 수락·거절·취소는 "두 사람 번호 확인(트랜잭션 밖) → 트랜잭션 시작"으로 나눠야 해서 트랜잭션을 코드로 연다
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    // ───────────── 신청 ─────────────

    /** 친구 교환 신청. 교환 한 줄만 저장하고, 도전은 상대가 수락할 때 만든다 */
    @Transactional
    public SwapResponse request(AuthUser me, SwapRequest request) {
        LocalDateTime now = now();
        LocalDate today = now.toLocalDate();
        Long partnerId = request.partnerId();
        int days = request.durationDays();

        // 입력 형식 (DB를 보기 전에): 교환 기간 1·3·7일, 자기 자신이 아님
        if (!SwapRules.DURATIONS.contains(days)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "교환 기간은 1·3·7일 중에서 골라 주세요.");
        }
        if (partnerId.equals(me.id())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "나 자신과는 교환할 수 없습니다. 친구를 골라 주세요.");
        }

        // ① 두 사람의 사용자 행을 번호 순으로 잠근다 (반드시 이 트랜잭션의 첫 SQL)
        //    → 같은 두 사람의 신청·수락이 한 줄로 서고, 아래에서 센 동시 도전 수가 틀리지 않는다
        User partner = lockUsersInOrder(me.id(), partnerId, "상대 사용자를 찾을 수 없습니다.").get(partnerId);
        String name = partner.getNickname();

        // ② 권한: 친구에게만 신청할 수 있다
        if (!friendService.areFriends(me.id(), partnerId)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "친구에게만 교환을 신청할 수 있습니다. 먼저 친구 요청을 보내 주세요.");
        }

        // ③ 두 루틴을 번호 순으로 읽기 잠금 → 신청하는 사이에 루틴이 지워지거나 기간이 바뀌지 않는다
        Map<Long, Routine> routines = lockRoutinesInOrder(request.myRoutineId(), request.partnerRoutineId());
        Routine mine = routines.get(request.myRoutineId());
        if (mine == null || mine.getStatus() == RoutineStatus.DELETED) {
            throw routineNotFound();
        }
        if (!mine.isOwnedBy(me.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "내가 만든 루틴으로만 교환을 신청할 수 있습니다.");
        }
        Routine theirs = routines.get(request.partnerRoutineId());
        if (theirs == null || theirs.getStatus() != RoutineStatus.PUBLIC) {
            throw routineNotFound(); // 남의 비공개·숨김 루틴은 없는 것처럼 (따라 하기와 같음)
        }
        if (!theirs.isOwnedBy(partnerId)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "고른 루틴은 " + name + "님의 루틴이 아닙니다. " + name + "님의 공개 루틴 중에서 골라 주세요.");
        }

        // ④ 교환 조건 (400): 같은 분야, 두 루틴 모두 교환 기간 이상, 시작일 내일 ~ 7일 후
        if (mine.getCategory() != theirs.getCategory()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "같은 분야의 루틴끼리만 교환할 수 있습니다. (내 루틴: "
                    + mine.getCategory().label() + ", " + name + "님의 루틴: " + theirs.getCategory().label() + ")");
        }
        requireLongEnough(mine, days, "내 루틴");
        requireLongEnough(theirs, days, name + "님의 루틴");
        LocalDate firstStartDate = today.plusDays(1);
        LocalDate lastStartDate = today.plusDays(SwapRules.MAX_START_AFTER_DAYS);
        if (request.startDate().isBefore(firstStartDate) || request.startDate().isAfter(lastStartDate)) {
            throw new ApiException(ErrorCode.DATE_NOT_ALLOWED, "교환 시작일은 내일(" + firstStartDate + ")부터 "
                    + SwapRules.MAX_START_AFTER_DAYS + "일 후(" + lastStartDate + ")까지 고를 수 있습니다.");
        }
        // 둘 중 하나라도 요일 루틴이면 월요일에만 시작 (12-4). 내일 ~ 7일 후 안에 월요일이 꼭 있다
        if (!startsOnTime(request.startDate(), mine, theirs)) {
            throw new ApiException(ErrorCode.DATE_NOT_ALLOWED, "요일 루틴으로 하는 교환은 월요일에만 시작할 수 있습니다. (가장 가까운 월요일: "
                    + ScheduleType.firstMondayFrom(firstStartDate) + ")");
        }

        // ⑤ 상태 (409): 내 루틴이 공개 중, 두 사람 사이에 진행 중인 교환 없음, 양쪽 모두 도전할 자리 있음
        if (mine.getStatus() != RoutineStatus.PUBLIC) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "공개 중인 루틴으로만 교환할 수 있습니다. 내 루틴을 공개로 바꾼 뒤 신청해 주세요.");
        }
        requireNoActiveSwap(me.id(), partner, today);
        trialService.settleOverdue(me.id(), today); // 날짜로 끝난 도전을 먼저 완주로 저장 → 자리 수에서 빠짐
        trialService.settleOverdue(partnerId, today);
        requireSlot(me.id(), theirs, null);   // 나는 상대 루틴을 하게 된다
        requireSlot(partnerId, mine, name);    // 상대는 내 루틴을 하게 된다

        // ⑥ 저장: 교환 한 줄 (최종 방어선: active_key 유니크 제약)
        Swap swap = swapRepository.save(Swap.friendRequest(me.id(), mine.getId(), partnerId, theirs.getId(),
                mine.getCategory(), days, request.startDate(), now));
        return toResponse(swap, me.id(), today);
    }

    // ───────────── 수락·거절·취소 ─────────────

    /**
     * 수락: 교환 ACCEPTED + 도전 2건(각자 상대 루틴의 1~N일차 스냅샷)을 한 트랜잭션으로 저장한다.
     * 중간에 실패하면 모두 되돌려져서 교환은 REQUESTED, 도전은 0건 그대로다.
     */
    public SwapResponse accept(Long swapId, AuthUser me) {
        SwapParticipants participants = participantsOf(swapId, me); // 트랜잭션 밖: 누구를 잠글지 확인
        return inTransaction(() -> {
            LocalDateTime now = now();
            LocalDate today = now.toLocalDate();

            // ① 두 사람의 사용자 행(번호 순) → ② 교환 행 잠금
            Map<Long, User> users = lockUsersInOrder(participants.requesterId(), participants.partnerId(),
                    "사용자를 찾을 수 없습니다.");
            Swap swap = swapRepository.findByIdForUpdate(swapId).orElseThrow(SwapService::swapNotFound);

            // ③ 권한: 받은 사람만
            if (swap.isRequester(me.id())) {
                throw new ApiException(ErrorCode.FORBIDDEN, "교환 신청은 받은 사람만 수락할 수 있습니다.");
            }
            // ④ 상태: 아직 답을 기다리는 신청이고 시작일 전인지
            requireRequested(swap, today);
            User requester = users.get(swap.getRequesterId());
            String name = requester.getNickname();
            if (!friendService.areFriends(requester.getId(), me.id())) {
                throw new ApiException(ErrorCode.STATE_CONFLICT, name + "님과 친구 관계가 끊어져서 수락할 수 없습니다. 거절해 주세요.");
            }

            // ⑤ 두 루틴 읽기 잠금(번호 순) → 신청 뒤에 바뀌었을 수 있으니 다시 확인
            Map<Long, Routine> routines = lockRoutinesInOrder(swap.getRequesterRoutineId(), swap.getPartnerRoutineId());
            Routine theirs = routines.get(swap.getRequesterRoutineId()); // 내가(받은 사람) 해 볼 루틴
            Routine mine = routines.get(swap.getPartnerRoutineId());     // 신청자가 해 볼 내 루틴
            requireStillSwappable(swap, mine, theirs, name);

            // ⑥ 날짜로 끝난 도전을 먼저 완주로 저장한 뒤 양쪽 자리 확인
            trialService.settleOverdue(me.id(), today);
            trialService.settleOverdue(requester.getId(), today);
            requireSlot(me.id(), theirs, null);
            requireSlot(requester.getId(), mine, name);

            // ⑦ 저장: 교환 수락 → 도전 2건 (각자 상대 루틴을 1일차부터 교환 기간만큼, 같은 시작일)
            swap.accept(now);
            trialService.startSwapTrial(me.id(), theirs, swap.getId(), swap.getStartDate(), swap.getDurationDays(), now);
            trialService.startSwapTrial(requester.getId(), mine, swap.getId(), swap.getStartDate(),
                    swap.getDurationDays(), now);
            return toResponse(swap, me.id(), today);
        });
    }

    /** 거절: 받은 사람만, 답을 기다리는 신청만 */
    public SwapResponse reject(Long swapId, AuthUser me) {
        SwapParticipants participants = participantsOf(swapId, me);
        return inTransaction(() -> {
            LocalDateTime now = now();
            LocalDate today = now.toLocalDate();
            lockUsersInOrder(participants.requesterId(), participants.partnerId(), "사용자를 찾을 수 없습니다.");
            Swap swap = swapRepository.findByIdForUpdate(swapId).orElseThrow(SwapService::swapNotFound);

            if (swap.isRequester(me.id())) {
                throw new ApiException(ErrorCode.FORBIDDEN, "교환 신청은 받은 사람만 거절할 수 있습니다. 보낸 신청은 취소해 주세요.");
            }
            requireRequested(swap, today);
            swap.reject(now);
            return toResponse(swap, me.id(), today);
        });
    }

    /**
     * 취소: 답을 기다리는 신청은 신청자만 거둘 수 있고(신청 취소),
     * 수락된 교환은 시작일 전까지 둘 중 누구나 취소할 수 있다(확정 취소, 도전 2건도 함께 취소).
     * 시작한 뒤에는 각자 내 도전에서 그만두기(중도 포기)를 한다.
     */
    public SwapResponse cancel(Long swapId, AuthUser me) {
        SwapParticipants participants = participantsOf(swapId, me);
        return inTransaction(() -> {
            LocalDateTime now = now();
            LocalDate today = now.toLocalDate();
            lockUsersInOrder(participants.requesterId(), participants.partnerId(), "사용자를 찾을 수 없습니다.");
            Swap swap = swapRepository.findByIdForUpdate(swapId).orElseThrow(SwapService::swapNotFound);
            List<Trial> trials = swap.getStatus() == SwapStatus.ACCEPTED
                    ? trialRepository.findBySwapId(swap.getId())
                    : List.of();

            switch (swap.statusOn(today, trials)) {
                case REQUESTED -> {
                    if (!swap.isRequester(me.id())) {
                        throw new ApiException(ErrorCode.FORBIDDEN, "받은 교환 신청은 거절로 처리해 주세요.");
                    }
                    swap.cancel();
                }
                case ACCEPTED -> {
                    if (!swap.isBeforeStart(today)) {
                        throw new ApiException(ErrorCode.STATE_CONFLICT,
                                "이미 시작한 교환은 취소할 수 없습니다. 그만두려면 내 도전에서 그만두기를 해 주세요.");
                    }
                    // 도전 2건도 함께 취소 → 동시 도전 수에서 빠지고 같은 루틴을 다시 시작할 수 있다
                    trials.forEach(trial -> trial.cancelBySwap(now));
                    trialRepository.flush(); // 도전 취소를 바로 DB에 반영 (동시 변경이 있었으면 여기서 409)
                    swap.cancel();
                }
                case EXPIRED -> throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "시작일(" + swap.getStartDate() + ")이 되어 이미 만료된 신청입니다.");
                default -> throw new ApiException(ErrorCode.STATE_CONFLICT, "이미 끝난 교환입니다. 새로고침 후 다시 확인해 주세요.");
            }
            return toResponse(swap, me.id(), today);
        });
    }

    // ───────────── 조회 ─────────────

    /** 내 교환 목록 (내가 신청했거나 받은 것, 최근 신청 순). 조회만 하고 DB는 바꾸지 않는다 */
    @Transactional(readOnly = true)
    public SwapListResponse mySwaps(AuthUser me) {
        return new SwapListResponse(toResponses(swapRepository.findMine(me.id()), me.id(), today()));
    }

    // ───────────── 검사 ─────────────

    /** 교환이 있는지(404), 내가 당사자인지(403) 확인하고 두 사람 번호를 돌려준다. 트랜잭션 밖에서 부른다 */
    private SwapParticipants participantsOf(Long swapId, AuthUser me) {
        SwapParticipants participants = swapRepository.findParticipants(swapId).orElseThrow(SwapService::swapNotFound);
        if (!participants.involves(me.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "내 교환만 수락·거절·취소할 수 있습니다.");
        }
        return participants;
    }

    /** 아직 답을 기다리는 신청인지. 시작일이 됐으면 만료 안내 */
    private static void requireRequested(Swap swap, LocalDate today) {
        SwapStatus current = swap.statusOn(today, List.of());
        if (current == SwapStatus.EXPIRED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "시작일(" + swap.getStartDate() + ")이 되어 만료된 신청입니다. 새로 신청해 주세요.");
        }
        if (current != SwapStatus.REQUESTED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "이미 처리된 교환 신청입니다. 새로고침 후 다시 확인해 주세요.");
        }
    }

    /** 루틴 기간이 교환 기간 이상인지 (신청할 때, 400) */
    private static void requireLongEnough(Routine routine, int days, String whose) {
        if (routine.getDurationDays() < days) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "교환 기간(" + days + "일)보다 짧은 루틴은 교환에 쓸 수 없습니다. ("
                    + whose + ": " + routine.getDurationDays() + "일)");
        }
    }

    /** 수락할 때 다시 확인: 신청 뒤에 루틴이 비공개·삭제되거나 분야·기간이 바뀌었을 수 있다 (409) */
    private static void requireStillSwappable(Swap swap, Routine mine, Routine theirs, String name) {
        if (theirs == null || theirs.getStatus() != RoutineStatus.PUBLIC) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, name + "님의 루틴이 비공개가 되거나 삭제되어 수락할 수 없습니다. 거절해 주세요.");
        }
        if (mine == null || mine.getStatus() == RoutineStatus.DELETED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "교환에 쓰인 내 루틴을 삭제해서 수락할 수 없습니다. 거절해 주세요.");
        }
        if (mine.getStatus() != RoutineStatus.PUBLIC) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "내 루틴이 공개 상태가 아니라서 수락할 수 없습니다. 공개로 바꾼 뒤 수락하거나 거절해 주세요.");
        }
        if (mine.getCategory() != swap.getCategory() || theirs.getCategory() != swap.getCategory()) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "신청 뒤에 루틴의 분야가 바뀌어 수락할 수 없습니다. 거절해 주세요.");
        }
        int days = swap.getDurationDays();
        if (mine.getDurationDays() < days || theirs.getDurationDays() < days) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "신청 뒤에 루틴의 기간이 교환 기간(" + days + "일)보다 짧아져 수락할 수 없습니다. 거절해 주세요.");
        }
        // 신청 뒤에 일수 루틴을 요일 루틴으로 바꿨다면 월요일이 아닌 시작일과 맞지 않는다 (12-4)
        if (!startsOnTime(swap.getStartDate(), mine, theirs)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "신청 뒤에 루틴이 요일 루틴으로 바뀌어, 월요일이 아닌 시작일("
                    + swap.getStartDate() + ")로는 수락할 수 없습니다. 거절해 주세요.");
        }
    }

    /** 두 루틴 모두 그 날짜에 시작할 수 있는지 (요일 루틴은 월요일에만) */
    private static boolean startsOnTime(LocalDate startDate, Routine mine, Routine theirs) {
        return mine.getScheduleType().canStartOn(startDate) && theirs.getScheduleType().canStartOn(startDate);
    }

    /**
     * 두 사람 사이에 진행 중(REQUESTED·ACCEPTED)인 교환이 없는지.
     * 날짜로 만료·종료된 교환이면 여기서 그 상태를 저장하고(active_key를 비움) 새 신청을 받는다.
     */
    private void requireNoActiveSwap(Long me, User partner, LocalDate today) {
        Optional<Swap> found = swapRepository.findByActiveKeyForUpdate(Swap.pairKey(me, partner.getId()));
        if (found.isEmpty()) {
            return;
        }
        Swap active = found.get();
        if (active.settle(today, trialRepository.findBySwapId(active.getId()))) {
            // active_key를 비운 것을 새 교환을 저장하기 전에 DB에 반영한다 → 유니크 제약에 걸리지 않음
            swapRepository.flush();
            return;
        }
        String name = partner.getNickname();
        if (active.getStatus() == SwapStatus.REQUESTED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, active.isRequester(me)
                    ? name + "님에게 보낸 교환 신청이 아직 답을 기다리고 있습니다. 상대가 답하거나 내가 취소한 뒤에 다시 신청할 수 있습니다."
                    : name + "님이 보낸 교환 신청이 있습니다. 받은 신청에서 수락하거나 거절해 주세요.");
        }
        throw new ApiException(ErrorCode.STATE_CONFLICT, name + "님과 진행 중인 교환이 있습니다. 두 도전이 모두 끝나면 다시 신청할 수 있습니다.");
    }

    /**
     * 그 사람이 이 루틴에 새로 도전할 자리가 있는지: 같은 루틴에 진행 중인 도전이 없고, 동시 도전이 10개 미만.
     *
     * @param name 상대 닉네임. 나에 대한 검사면 null (안내 문구만 다름)
     */
    private void requireSlot(Long userId, Routine routineToTry, String name) {
        if (trialRepository.existsByUserIdAndRoutineIdAndStatus(userId, routineToTry.getId(), TrialStatus.ACTIVE)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, name == null
                    ? "이미 이 루틴(" + routineToTry.getTitle() + ")에 도전하고 있습니다. 진행 중인 도전이 끝나면 교환할 수 있습니다."
                    : name + "님이 이미 내 루틴(" + routineToTry.getTitle() + ")에 도전하고 있습니다. 그 도전이 끝나면 교환할 수 있습니다.");
        }
        if (trialRepository.countByUserIdAndStatus(userId, TrialStatus.ACTIVE) >= TrialRules.MAX_ACTIVE_TRIALS) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, name == null
                    ? "동시에 진행할 수 있는 도전은 " + TrialRules.MAX_ACTIVE_TRIALS + "개까지입니다. 진행 중인 도전을 끝내거나 그만둔 뒤에 교환해 주세요."
                    : name + "님의 동시 도전이 " + TrialRules.MAX_ACTIVE_TRIALS + "개라서 지금은 교환할 수 없습니다.");
        }
    }

    // ───────────── 잠금 ─────────────

    /** 두 사용자 행을 번호가 작은 쪽부터 잠근다 (잠금 순서를 항상 같게 → 교착 상태 방지) */
    private Map<Long, User> lockUsersInOrder(Long a, Long b, String notFoundMessage) {
        Map<Long, User> users = new HashMap<>();
        for (Long id : new Long[]{Math.min(a, b), Math.max(a, b)}) {
            users.put(id, userRepository.findByIdForUpdate(id)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, notFoundMessage)));
        }
        return users;
    }

    /** 두 루틴을 번호 순으로 읽기 잠금(FOR SHARE). 없는 루틴은 결과에 없다 */
    private Map<Long, Routine> lockRoutinesInOrder(Long a, Long b) {
        Map<Long, Routine> routines = new HashMap<>();
        for (Long id : new TreeSet<>(List.of(a, b))) {
            routineRepository.findByIdForShare(id).ifPresent(routine -> routines.put(id, routine));
        }
        return routines;
    }

    private <T> T inTransaction(Supplier<T> work) {
        return transactionTemplate.execute(status -> work.get());
    }

    // ───────────── 응답 ─────────────

    private SwapResponse toResponse(Swap swap, Long me, LocalDate today) {
        return toResponses(List.of(swap), me, today).getFirst();
    }

    /** 여러 교환을 응답으로: 도전·루틴·상대·칭호를 종류마다 쿼리 한 번씩으로 구한다 */
    private List<SwapResponse> toResponses(List<Swap> swaps, Long me, LocalDate today) {
        if (swaps.isEmpty()) {
            return List.of();
        }
        Map<Long, List<Trial>> trialsBySwap = trialRepository.findBySwapIdIn(swaps.stream().map(Swap::getId).toList())
                .stream().collect(Collectors.groupingBy(Trial::getSwapId));
        Set<Long> routineIds = new HashSet<>();
        swaps.forEach(swap -> {
            routineIds.add(swap.getRequesterRoutineId());
            routineIds.add(swap.getPartnerRoutineId());
        });
        Map<Long, Routine> routines = routineRepository.findAllById(routineIds).stream()
                .collect(Collectors.toMap(Routine::getId, Function.identity()));
        Set<Long> otherIds = swaps.stream().map(swap -> swap.otherOf(me)).collect(Collectors.toSet());
        Map<Long, User> users = userRepository.findAllById(otherIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Title> titles = statsService.titles(otherIds);

        return swaps.stream().map(swap -> {
            List<Trial> trials = trialsBySwap.getOrDefault(swap.getId(), List.of());
            SwapStatus status = swap.statusOn(today, trials);
            Trial myTrial = trials.stream().filter(trial -> trial.isOwnedBy(me)).findFirst().orElse(null);
            Trial partnerTrial = trials.stream().filter(trial -> !trial.isOwnedBy(me)).findFirst().orElse(null);
            Routine myRoutine = routines.get(swap.routineOf(me));
            Routine partnerRoutine = routines.get(swap.routineToTryBy(me));
            User other = users.get(swap.otherOf(me));

            return new SwapResponse(swap.getId(), swap.getType(), status, statusLabel(swap, status, today),
                    swap.isRequester(me) ? Direction.SENT : Direction.RECEIVED,
                    new FriendUserResponse(other.getId(), other.getNickname(), Title.labelOf(titles.get(other.getId()))),
                    swap.getCategory(), swap.getCategory().label(), swap.getDurationDays(), swap.getStartDate(),
                    routineRef(myRoutine), routineRef(partnerRoutine),
                    scopeOf(myTrial, partnerRoutine, swap), scopeOf(partnerTrial, myRoutine, swap),
                    trialRef(myTrial, today, true), trialRef(partnerTrial, today, false),
                    swap.getCreatedAt(), swap.getRespondedAt());
        }).toList();
    }

    private static String statusLabel(Swap swap, SwapStatus status, LocalDate today) {
        return switch (status) {
            case REQUESTED -> "수락 대기";
            case ACCEPTED -> swap.isBeforeStart(today) ? "시작 전" : "진행 중";
            case REJECTED -> "거절됨";
            case CANCELED -> "취소됨";
            case EXPIRED -> "만료됨";
            case ENDED -> "끝남";
        };
    }

    private static RoutineRef routineRef(Routine routine) {
        return new RoutineRef(routine.getId(), routine.getTitle(), routine.getDurationDays());
    }

    /** 도전이 있으면 도전의 범위, 수락 전이면 지금 루틴 기간으로 계산 (교환 기간 = 루틴 기간이면 FULL) */
    private static TrialScope scopeOf(Trial trial, Routine routineToTry, Swap swap) {
        if (trial != null) {
            return trial.getScope();
        }
        return swap.getDurationDays() == routineToTry.getDurationDays() ? TrialScope.FULL : TrialScope.TASTE;
    }

    /** 도전 요약. 상대 도전은 번호를 빼서 상대의 체크리스트를 열 수 없게 한다 */
    private static TrialRef trialRef(Trial trial, LocalDate today, boolean mine) {
        if (trial == null) {
            return null;
        }
        TrialSummaryResponse summary = TrialSummaryResponse.of(trial, today, null);
        return new TrialRef(mine ? trial.getId() : null, summary.status(), summary.statusLabel(),
                trial.getDoneDays(), trial.getWorkDays(), trial.achievementRate());
    }

    private static ApiException swapNotFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "교환을 찾을 수 없습니다.");
    }

    private static ApiException routineNotFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "루틴을 찾을 수 없습니다.");
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
