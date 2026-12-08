package kr.ac.jbnu.ath.webserviceproject202117321.friend;

import jakarta.validation.Valid;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.LoginUser;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendListResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendRequestsResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.friend.dto.FriendshipResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 친구 API (design.md 9장 "친구"). 모두 로그인이 필요하다 (@PublicApi 없음) */
@RestController
@RequiredArgsConstructor
public class FriendController {

    private final FriendService friendService;

    @PostMapping("/api/friends/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public FriendshipResponse request(@LoginUser AuthUser user, @Valid @RequestBody FriendRequest request) {
        return friendService.request(user, request.nickname());
    }

    @GetMapping("/api/friends/requests")
    public FriendRequestsResponse requests(@LoginUser AuthUser user) {
        return friendService.requests(user);
    }

    @PostMapping("/api/friends/requests/{id}/accept")
    public FriendshipResponse accept(@PathVariable Long id, @LoginUser AuthUser user) {
        return friendService.accept(id, user);
    }

    @PostMapping("/api/friends/requests/{id}/reject")
    public FriendshipResponse reject(@PathVariable Long id, @LoginUser AuthUser user) {
        return friendService.reject(id, user);
    }

    @PostMapping("/api/friends/requests/{id}/cancel")
    public FriendshipResponse cancel(@PathVariable Long id, @LoginUser AuthUser user) {
        return friendService.cancel(id, user);
    }

    @GetMapping("/api/friends")
    public FriendListResponse friends(@LoginUser AuthUser user) {
        return friendService.friends(user);
    }

    @DeleteMapping("/api/friends/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long id, @LoginUser AuthUser user) {
        friendService.remove(id, user);
    }
}
