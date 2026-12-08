package kr.ac.jbnu.ath.webserviceproject202117321.friend;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ApiException;
import kr.ac.jbnu.ath.webserviceproject202117321.common.error.ErrorCode;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendListResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendRequestsResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendUserResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendshipResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendshipResponse.Direction;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.StatsService;
import kr.ac.jbnu.ath.webserviceproject202117321.stats.Title;
import kr.ac.jbnu.ath.webserviceproject202117321.user.User;
import kr.ac.jbnu.ath.webserviceproject202117321.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 친구: 요청·수락·거절·요청 취소·삭제·목록 (design.md 5-3, 6장 "친구").
 * 검사 순서: (인터셉터가 로그인 확인) → 대상이 있는지 → 권한(이 관계에서 내가 할 수 있는 행동인지) → 상태 → 저장
 *
 * <p>요청은 두 사람의 사용자 행을 번호가 작은 사람부터 잠근 뒤에 관계를 확인한다 →
 * 두 사람이 서로에게 동시에 요청해도 한 줄로 서서, 먼저 온 요청만 저장되고 나중 요청은 "상대가 이미 보냈다"는 안내를 받는다.
 * (교환 수락도 두 사용자를 번호 순으로 잠그므로 순서가 같아 서로 기다리며 멈추지 않는다)
 */
@Service
@RequiredArgsConstructor
public class FriendService {

    private final FriendshipRepository friendshipRepository;
    private final UserRepository userRepository;
    private final StatsService statsService;
    private final Clock clock;

    // ───────────── 요청 ─────────────

    /** 닉네임으로 친구 요청. 처음이면 관계 줄을 새로 만들고, 거절·취소·삭제된 사이면 그 줄을 다시 요청 상태로 */
    @Transactional
    public FriendshipResponse request(AuthUser me, String nickname) {
        LocalDateTime now = LocalDateTime.now(clock);

        // ① 대상: 닉네임(대소문자 무시)으로 찾는다. 없으면 404, 나 자신이면 400
        User target = userRepository.findByNicknameIgnoreCase(nickname.strip())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "닉네임이 '" + nickname.strip() + "'인 사용자를 찾을 수 없습니다."));
        if (target.getId().equals(me.id())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "나 자신에게는 친구 요청을 보낼 수 없습니다.");
        }

        // ② 두 사람의 사용자 행을 번호가 작은 사람부터 잠근다 → 같은 두 사람의 요청은 여기서 한 줄로 선다
        lockUsersInOrder(me.id(), target.getId());

        // ③ 두 사람 사이의 관계 줄 확인 (잠금을 얻은 뒤라 앞 요청이 저장한 줄까지 보인다)
        String pairKey = Friendship.pairKey(me.id(), target.getId());
        Optional<Friendship> existing = friendshipRepository.findByPairKeyForUpdate(pairKey);
        Friendship friendship;
        if (existing.isEmpty()) {
            // 처음 요청: 새 줄 (동시에 뚫려 들어와도 pair_key 유니크 제약이 한 줄만 남긴다)
            friendship = friendshipRepository.save(Friendship.request(me.id(), target.getId(), now));
        } else {
            friendship = existing.get();
            requireRequestable(friendship, me, target);
            friendship.requestAgain(me.id(), target.getId(), now); // 거절·취소·삭제된 사이 → 같은 줄을 다시 요청 상태로
        }
        return toResponse(friendship, me.id());
    }

    /** 이미 친구이거나 둘 사이에 대기 중인 요청이 있으면 409 (누가 보냈는지에 따라 안내를 다르게) */
    private static void requireRequestable(Friendship friendship, AuthUser me, User target) {
        switch (friendship.getStatus()) {
            case ACCEPTED -> throw new ApiException(ErrorCode.STATE_CONFLICT,
                    target.getNickname() + "님과는 이미 친구입니다.");
            case PENDING -> {
                if (friendship.getRequesterId().equals(me.id())) {
                    throw new ApiException(ErrorCode.STATE_CONFLICT,
                            target.getNickname() + "님에게 이미 친구 요청을 보냈습니다. 상대가 수락하면 친구가 됩니다.");
                }
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        target.getNickname() + "님이 먼저 친구 요청을 보냈습니다. 받은 요청에서 수락해 주세요.");
            }
            default -> {
                // REJECTED·CANCELED·REMOVED → 다시 요청할 수 있음
            }
        }
    }

    // ───────────── 답하기·취소·삭제 ─────────────

    /** 받은 요청 수락 (받은 사람만) */
    @Transactional
    public FriendshipResponse accept(Long friendshipId, AuthUser me) {
        Friendship friendship = lockInvolved(friendshipId, me);
        if (!friendship.getAddresseeId().equals(me.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "친구 요청은 받은 사람만 수락할 수 있습니다.");
        }
        friendship.accept(LocalDateTime.now(clock));
        return toResponse(friendship, me.id());
    }

    /** 받은 요청 거절 (받은 사람만) */
    @Transactional
    public FriendshipResponse reject(Long friendshipId, AuthUser me) {
        Friendship friendship = lockInvolved(friendshipId, me);
        if (!friendship.getAddresseeId().equals(me.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "친구 요청은 받은 사람만 거절할 수 있습니다.");
        }
        friendship.reject(LocalDateTime.now(clock));
        return toResponse(friendship, me.id());
    }

    /** 보낸 요청 취소 (보낸 사람만) */
    @Transactional
    public FriendshipResponse cancel(Long friendshipId, AuthUser me) {
        Friendship friendship = lockInvolved(friendshipId, me);
        if (!friendship.getRequesterId().equals(me.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "친구 요청은 보낸 사람만 취소할 수 있습니다.");
        }
        friendship.cancel(LocalDateTime.now(clock));
        return toResponse(friendship, me.id());
    }

    /** 친구 삭제 (둘 중 누구나). 이미 확정된 교환은 그대로 이어진다 */
    @Transactional
    public void remove(Long friendshipId, AuthUser me) {
        Friendship friendship = lockInvolved(friendshipId, me);
        friendship.remove(LocalDateTime.now(clock));
    }

    // ───────────── 조회 ─────────────

    /** 대기 중인 요청: 받은 것과 보낸 것 */
    @Transactional(readOnly = true)
    public FriendRequestsResponse requests(AuthUser me) {
        List<Friendship> received = friendshipRepository
                .findByAddresseeIdAndStatusOrderByRequestedAtDescIdDesc(me.id(), FriendshipStatus.PENDING);
        List<Friendship> sent = friendshipRepository
                .findByRequesterIdAndStatusOrderByRequestedAtDescIdDesc(me.id(), FriendshipStatus.PENDING);
        return new FriendRequestsResponse(toResponses(received, me.id()), toResponses(sent, me.id()));
    }

    /** 친구 목록 (상대 닉네임 순) */
    @Transactional(readOnly = true)
    public FriendListResponse friends(AuthUser me) {
        List<FriendshipResponse> items = toResponses(friendshipRepository.findFriendsOf(me.id()), me.id()).stream()
                .sorted(Comparator.comparing((FriendshipResponse f) -> f.user().nickname(), String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new FriendListResponse(items);
    }

    /** 두 사람이 지금 친구인지 (친구 교환 신청에 씀, M4-2) */
    @Transactional(readOnly = true)
    public boolean areFriends(Long a, Long b) {
        return friendshipRepository.findByPairKey(Friendship.pairKey(a, b))
                .map(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .orElse(false);
    }

    // ───────────── 공통 ─────────────

    /** 관계 줄을 잠그고 읽는다 → 없으면 404, 내가 당사자가 아니면 403 */
    private Friendship lockInvolved(Long friendshipId, AuthUser me) {
        Friendship friendship = friendshipRepository.findByIdForUpdate(friendshipId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "친구 요청을 찾을 수 없습니다."));
        if (!friendship.involves(me.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "내 친구 요청·친구 관계만 처리할 수 있습니다.");
        }
        return friendship;
    }

    /** 두 사용자 행을 번호가 작은 쪽부터 잠근다 (잠금 순서를 항상 같게 → 교착 상태 방지) */
    private void lockUsersInOrder(Long a, Long b) {
        for (Long id : new Long[]{Math.min(a, b), Math.max(a, b)}) {
            userRepository.findByIdForUpdate(id)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다."));
        }
    }

    private FriendshipResponse toResponse(Friendship friendship, Long me) {
        return toResponses(List.of(friendship), me).getFirst();
    }

    /** 여러 관계를 응답으로: 상대들의 닉네임·칭호를 쿼리 한 번씩으로 구한다 */
    private List<FriendshipResponse> toResponses(List<Friendship> friendships, Long me) {
        if (friendships.isEmpty()) {
            return List.of();
        }
        Set<Long> otherIds = friendships.stream().map(f -> f.otherOf(me)).collect(Collectors.toSet());
        Map<Long, User> users = userRepository.findAllById(otherIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Title> titles = statsService.titles(otherIds);

        return friendships.stream().map(f -> {
            User other = users.get(f.otherOf(me));
            FriendUserResponse user = new FriendUserResponse(other.getId(), other.getNickname(),
                    Title.labelOf(titles.get(other.getId())));
            Direction direction = f.getRequesterId().equals(me) ? Direction.SENT : Direction.RECEIVED;
            return new FriendshipResponse(f.getId(), f.getStatus(), direction, user, f.getRequestedAt(),
                    f.getRespondedAt());
        }).toList();
    }
}
