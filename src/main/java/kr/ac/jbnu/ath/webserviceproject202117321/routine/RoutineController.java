package kr.ac.jbnu.ath.webserviceproject202117321.routine;

import java.util.List;

import jakarta.validation.Valid;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.LoginUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.PublicApi;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineDetailResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutinePageResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.RoutineSummaryResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.UserRoutinesResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.routine.dto.VisibilityRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 루틴 API (design.md 9장 "루틴"). @PublicApi가 없는 API는 인터셉터가 로그인을 먼저 확인한다 */
@RestController
@RequiredArgsConstructor
public class RoutineController {

    private final RoutineService routineService;

    @PublicApi
    @GetMapping("/api/routines")
    public RoutinePageResponse list(@RequestParam(defaultValue = "new") String sort,
                                    @RequestParam(required = false) Category category,
                                    @RequestParam(required = false) Integer minDays,
                                    @RequestParam(required = false) Integer maxDays,
                                    @RequestParam(required = false) Integer maxMinutes,
                                    @RequestParam(defaultValue = "false") boolean verified,
                                    @RequestParam(defaultValue = "0") int page) {
        return routineService.list(sort, category, minDays, maxDays, maxMinutes, verified, page);
    }

    /** 공개 API지만 로그인했으면 작성자인지 확인해서 비공개 루틴도 보여 준다 */
    @PublicApi
    @GetMapping("/api/routines/{id}")
    public RoutineDetailResponse detail(@PathVariable Long id, @LoginUser(required = false) AuthUser user) {
        return routineService.detail(id, user);
    }

    @PublicApi
    @GetMapping("/api/users/{userId}/routines")
    public UserRoutinesResponse userRoutines(@PathVariable Long userId) {
        return routineService.userRoutines(userId);
    }

    @GetMapping("/api/me/routines")
    public List<RoutineSummaryResponse> myRoutines(@LoginUser AuthUser user) {
        return routineService.myRoutines(user);
    }

    @PostMapping("/api/routines")
    @ResponseStatus(HttpStatus.CREATED)
    public RoutineDetailResponse create(@LoginUser AuthUser user, @Valid @RequestBody RoutineRequest request) {
        return routineService.create(user, request);
    }

    @PutMapping("/api/routines/{id}")
    public RoutineDetailResponse update(@PathVariable Long id, @LoginUser AuthUser user,
                                        @Valid @RequestBody RoutineRequest request) {
        return routineService.update(id, user, request);
    }

    @PatchMapping("/api/routines/{id}/visibility")
    public RoutineDetailResponse changeVisibility(@PathVariable Long id, @LoginUser AuthUser user,
                                                  @Valid @RequestBody VisibilityRequest request) {
        return routineService.changeVisibility(id, user, request.visibility());
    }

    @DeleteMapping("/api/routines/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @LoginUser AuthUser user) {
        routineService.delete(id, user);
    }
}
