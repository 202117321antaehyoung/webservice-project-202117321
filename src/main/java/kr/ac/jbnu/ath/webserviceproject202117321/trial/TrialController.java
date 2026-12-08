package kr.ac.jbnu.ath.webserviceproject202117321.trial;

import jakarta.validation.Valid;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.LoginUser;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.CheckRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.CheckResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.MyTrialsResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.StartTrialRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.TrialDetailResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.dto.TrialSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 도전(따라 하기) API (design.md 9장 "도전"). 모두 로그인이 필요하다 (@PublicApi 없음) */
@RestController
@RequiredArgsConstructor
public class TrialController {

    private final TrialService trialService;

    @PostMapping("/api/trials")
    @ResponseStatus(HttpStatus.CREATED)
    public TrialDetailResponse start(@LoginUser AuthUser user, @Valid @RequestBody StartTrialRequest request) {
        return trialService.start(user, request.routineId(), request.startDate());
    }

    @GetMapping("/api/me/trials")
    public MyTrialsResponse myTrials(@LoginUser AuthUser user) {
        return trialService.myTrials(user);
    }

    @GetMapping("/api/trials/{id}")
    public TrialDetailResponse detail(@PathVariable Long id, @LoginUser AuthUser user) {
        return trialService.detail(id, user);
    }

    @PatchMapping("/api/trials/{id}/items/{itemId}")
    public CheckResponse check(@PathVariable Long id, @PathVariable Long itemId, @LoginUser AuthUser user,
                               @Valid @RequestBody CheckRequest request) {
        return trialService.check(id, itemId, user, request.checked());
    }

    @PostMapping("/api/trials/{id}/days/{dayNo}/complete")
    public TrialSummaryResponse completeDay(@PathVariable Long id, @PathVariable int dayNo, @LoginUser AuthUser user) {
        return trialService.completeDay(id, dayNo, user);
    }

    @PostMapping("/api/trials/{id}/quit")
    public TrialSummaryResponse quit(@PathVariable Long id, @LoginUser AuthUser user) {
        return trialService.quit(id, user);
    }
}
