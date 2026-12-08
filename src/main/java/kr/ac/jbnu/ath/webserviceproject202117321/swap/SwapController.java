package kr.ac.jbnu.ath.webserviceproject202117321.swap;

import jakarta.validation.Valid;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.LoginUser;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapListResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.swap.dto.SwapResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 친구 교환 API (design.md 9장 "교환"). 모두 로그인이 필요하다 (@PublicApi 없음) */
@RestController
@RequiredArgsConstructor
public class SwapController {

    private final SwapService swapService;

    @PostMapping("/api/swaps")
    @ResponseStatus(HttpStatus.CREATED)
    public SwapResponse request(@LoginUser AuthUser user, @Valid @RequestBody SwapRequest request) {
        return swapService.request(user, request);
    }

    @GetMapping("/api/me/swaps")
    public SwapListResponse mySwaps(@LoginUser AuthUser user) {
        return swapService.mySwaps(user);
    }

    @PostMapping("/api/swaps/{id}/accept")
    public SwapResponse accept(@PathVariable Long id, @LoginUser AuthUser user) {
        return swapService.accept(id, user);
    }

    @PostMapping("/api/swaps/{id}/reject")
    public SwapResponse reject(@PathVariable Long id, @LoginUser AuthUser user) {
        return swapService.reject(id, user);
    }

    @PostMapping("/api/swaps/{id}/cancel")
    public SwapResponse cancel(@PathVariable Long id, @LoginUser AuthUser user) {
        return swapService.cancel(id, user);
    }
}
