package kr.ac.jbnu.ath.webserviceproject202117321.review;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.review.ReviewRepository.ReviewRow;
import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewPageResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewStatusResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewerResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.RoutineService;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsRules;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.Title;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.Trial;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialRepository;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialRules;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialScope;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialStatus;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 후기·하트 (design.md 6장 "도전"의 후기·하트).
 * 검사 순서: (인터셉터가 로그인 확인) → 입력 → 대상 도전이 있는지 → 본인 도전인지 → 상태(끝까지 갔는지)·중복·하트 조건 → 저장
 *
 * <p>잠금 순서는 따라 하기 시작과 같이 사용자 행 → 루틴 행 → 도전 행이다 (서로 반대 순서로 기다리며 멈추는 교착 상태를 막음).
 * 후기 저장과 하트 수 +1은 한 트랜잭션이라, 하트 수와 "하트를 준 후기 수"가 항상 같다.
 */
@Service
@RequiredArgsConstructor
public class ReviewService {

    static final int PAGE_SIZE = 20;

    private final ReviewRepository reviewRepository;
    private final TrialRepository trialRepository;
    private final RoutineRepository routineRepository;
    private final RoutineService routineService;
    private final UserRepository userRepository;
    private final StatsService statsService;
    private final Clock clock;

    // ───────────── 후기·하트 남기기 ─────────────

    @Transactional
    public ReviewResponse write(Long trialId, AuthUser user, ReviewRequest request) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        boolean hearted = request.hearted();
        String comment = request.comment() == null ? "" : request.comment().strip();
        if (comment.isEmpty() && !hearted) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "한 줄 평을 쓰거나 하트를 골라 주세요.");
        }

        // ① 내 사용자 행부터 잠근다 (첫 SQL) → 같은 사람의 후기·하트 요청은 한 줄로 서서 처리된다
        User reviewer = userRepository.findByIdForUpdate(user.id())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다."));
        // ② 어느 루틴의 도전인지 번호만 읽고(없으면 404) → ③ 루틴 행을 잠근다 (하트 수를 바꿀 수 있으므로)
        Long routineId = trialRepository.findRoutineIdById(trialId).orElseThrow(ReviewService::trialNotFound);
        routineRepository.findByIdForUpdate(routineId);
        // ④ 도전 행을 잠그고 읽는다 → 본인 도전인지(403)
        Trial trial = trialRepository.findByIdForUpdate(trialId).orElseThrow(ReviewService::trialNotFound);
        if (!trial.isOwnedBy(user.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "내 도전에만 후기를 남길 수 있습니다.");
        }
        // 내 루틴 하기에는 후기·하트를 받지 않는다 (자기 루틴에 하트를 줄 수 없게, 12-5)
        if (trial.isOwnRoutine()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "내 루틴에는 후기·하트를 남길 수 없습니다. 해 보니 고칠 곳이 있었다면 루틴을 고쳐 보세요.");
        }

        // ⑤ 끝까지 간 도전(완주·체험 완료)만. 날짜가 지나 사실상 끝난 도전은 여기서 완주로 저장한다(끝 처리)
        trial.settleIfOver(today);
        if (trial.getStatus() == TrialStatus.ACTIVE) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "아직 진행 중인 도전입니다. 마지막 일차(" + trial.getEndDate() + ")가 끝나면 후기를 남길 수 있습니다.");
        }
        if (trial.getStatus() != TrialStatus.COMPLETED) {
            throw new ApiException(ErrorCode.STATE_CONFLICT, "끝까지 간 도전(완주·체험 완료)에만 후기를 남길 수 있습니다.");
        }
        // ⑥ 도전 하나에 후기 하나 (최종 방어선: uk_reviews_trial)
        if (reviewRepository.existsByTrialId(trial.getId())) {
            throw new ApiException(ErrorCode.DUPLICATE, "이미 후기를 남긴 도전입니다.");
        }
        // ⑦ 하트 조건: FULL 완주 + 달성률 70% 이상 + 이 루틴에 아직 하트를 주지 않음 (최종 방어선: uk_reviews_heart_key)
        //    조건이 안 맞으면 후기도 저장하지 않고 409로 이유를 알려 준다 → 화면에서 하트를 빼고 다시 보내면 후기만 저장된다
        String heartKey = null;
        if (hearted) {
            Optional<String> blocked = heartBlockedReason(trial);
            if (blocked.isPresent()) {
                throw new ApiException(ErrorCode.STATE_CONFLICT, blocked.get() + " 하트 없이 후기만 남길 수 있습니다.");
            }
            heartKey = heartKey(user.id(), routineId);
        }

        // ⑧ 저장: 후기 1행 → (하트면) 루틴 하트 수 +1. 둘 중 하나라도 실패하면 둘 다 되돌려진다
        long reviewId = reviewRepository.insert(trial.getId(), user.id(), routineId, hearted, heartKey, comment, now);
        if (hearted) {
            reviewRepository.addHeart(routineId);
        }

        ReviewerResponse reviewerResponse = new ReviewerResponse(reviewer.getId(), reviewer.getNickname(),
                Title.labelOf(statsService.titleOf(reviewer.getId())));
        return new ReviewResponse(reviewId, reviewerResponse, hearted, comment, trial.achievementRate(),
                trial.getScope() == TrialScope.TASTE, tasteDays(trial.getScope(), trial.getDurationDays()), now);
    }

    // ───────────── 조회 ─────────────

    /** 루틴의 후기 목록 (최신순 20개씩). 루틴을 볼 수 있는 사람만 (공개 루틴은 누구나, 비공개·숨김은 작성자만) */
    @Transactional(readOnly = true)
    public ReviewPageResponse list(Long routineId, AuthUser viewer, int page) {
        routineService.findViewable(routineId, viewer);
        if (page < 0 || page > 10_000) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "쪽 번호가 올바르지 않습니다.");
        }

        List<ReviewRow> rows = reviewRepository.findPage(routineId, PAGE_SIZE + 1, page * PAGE_SIZE);
        boolean hasNext = rows.size() > PAGE_SIZE;
        List<ReviewRow> pageRows = hasNext ? rows.subList(0, PAGE_SIZE) : rows;

        // 이 쪽에 나오는 사람들의 칭호를 쿼리 한 번으로
        Set<Long> reviewerIds = pageRows.stream().map(ReviewRow::reviewerId).collect(Collectors.toSet());
        Map<Long, Title> titles = statsService.titles(reviewerIds);

        List<ReviewResponse> items = pageRows.stream()
                .map(row -> {
                    TrialScope scope = TrialScope.valueOf(row.scope());
                    return new ReviewResponse(row.id(),
                            new ReviewerResponse(row.reviewerId(), row.nickname(), Title.labelOf(titles.get(row.reviewerId()))),
                            row.hearted(), row.comment(), TrialRules.percent(row.doneDays(), row.workDays()),
                            scope == TrialScope.TASTE, tasteDays(scope, row.durationDays()), row.createdAt());
                })
                .toList();
        return new ReviewPageResponse(items, page, hasNext);
    }

    /**
     * 도전 상세에 넣을 후기 상태 (조회만, 저장하지 않음). 남의 도전이 아닌지는 부르는 쪽이 이미 확인했다.
     * 화면 안내용이고, 실제로 남길 때는 write가 잠금 안에서 다시 검사한다.
     */
    public ReviewStatusResponse statusOf(Trial trial, LocalDate today) {
        Optional<ReviewStatusResponse.Written> written = reviewRepository.findByTrialId(trial.getId())
                .map(r -> new ReviewStatusResponse.Written(r.id(), r.hearted(), r.comment(), r.createdAt()));
        if (written.isPresent()) {
            return new ReviewStatusResponse(false, false, null, written.get());
        }
        if (trial.isOwnRoutine() || trial.statusOn(today) != TrialStatus.COMPLETED) {
            return ReviewStatusResponse.CLOSED; // 내 루틴 하기는 후기 칸을 열지 않는다 (12-5)
        }
        Optional<String> blocked = heartBlockedReason(trial);
        return new ReviewStatusResponse(true, blocked.isEmpty(), blocked.orElse(null), null);
    }

    // ───────────── 공통 ─────────────

    /** 하트를 줄 수 없는 이유. 줄 수 있으면 비어 있음 (도전이 끝까지 간 상태라는 것은 부르는 쪽이 확인) */
    private Optional<String> heartBlockedReason(Trial trial) {
        if (trial.getScope() != TrialScope.FULL) {
            return Optional.of("체험 도전에는 하트를 줄 수 없습니다. 하트는 루틴 전체를 완주한 사람만 줄 수 있습니다.");
        }
        // 달성률 70% 이상: 완료 일차 × 100 ≥ 할 일이 있는 일차 × 70 (정수 비교)
        if (!StatsRules.atLeast(trial.getDoneDays(), trial.getWorkDays(), StatsRules.HEART_PERCENT)) {
            return Optional.of("하트는 달성률 " + StatsRules.HEART_PERCENT + "% 이상으로 완주한 도전만 줄 수 있습니다. (이 도전의 달성률 "
                    + trial.achievementRate() + "%)");
        }
        if (reviewRepository.existsHeart(heartKey(trial.getUserId(), trial.getRoutineId()))) {
            return Optional.of("이 루틴에는 이미 하트를 주었습니다. 하트는 같은 루틴에 한 번만 줄 수 있습니다.");
        }
        return Optional.empty();
    }

    /** 하트 키 "사용자ID:루틴ID": 하트를 준 후기에만 넣는다 → 유니크 제약이 같은 루틴에 두 번째 하트를 막는다 */
    static String heartKey(Long userId, Long routineId) {
        return userId + ":" + routineId;
    }

    /** 체험 후기면 체험한 일수, 아니면 null */
    private static Integer tasteDays(TrialScope scope, int durationDays) {
        return scope == TrialScope.TASTE ? durationDays : null;
    }

    private static ApiException trialNotFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "도전을 찾을 수 없습니다.");
    }
}
