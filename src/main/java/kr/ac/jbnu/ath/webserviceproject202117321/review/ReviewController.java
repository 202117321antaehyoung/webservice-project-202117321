package kr.ac.jbnu.ath.webserviceproject202117321.review;

import jakarta.validation.Valid;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.AuthUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.LoginUser;
import kr.ac.jbnu.ath.webserviceproject202117321.auth.PublicApi;
import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewPageResponse;
import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewRequest;
import kr.ac.jbnu.ath.webserviceproject202117321.review.dto.ReviewResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 후기·하트 API (design.md 9장 "도전"·"루틴") */
@RestController
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    /** 끝까지 간 내 도전에 후기(와 하트)를 남긴다 */
    @PostMapping("/api/trials/{id}/review")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse write(@PathVariable Long id, @LoginUser AuthUser user,
                                @Valid @RequestBody ReviewRequest request) {
        return reviewService.write(id, user, request);
    }

    /** 루틴의 후기 목록. 공개 API지만 로그인했으면 작성자인지 확인해서 비공개 루틴의 후기도 보여 준다 */
    @PublicApi
    @GetMapping("/api/routines/{id}/reviews")
    public ReviewPageResponse list(@PathVariable Long id, @LoginUser(required = false) AuthUser user,
                                   @RequestParam(defaultValue = "0") int page) {
        return reviewService.list(id, user, page);
    }
}
