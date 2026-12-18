package kr.ac.jbnu.ath.webserviceproject202117321.trial.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import kr.ac.jbnu.ath.webserviceproject202117321.routine.Category;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.Trial;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialMode;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialScope;
import kr.ac.jbnu.ath.webserviceproject202117321.trial.TrialStatus;

/**
 * 도전 한 건 요약 (내 도전 목록의 한 줄, 상세의 윗부분).
 * status는 DB 값이 아니라 오늘 기준 상태다: 마지막 일차의 날짜가 지났으면 DB가 아직 ACTIVE여도 COMPLETED로 보낸다.
 *
 * @param upcoming   시작일 전인 진행 중 도전 (화면의 "예정")
 * @param todayDayNo 오늘이 몇 일차인지. 진행 중(시작일~마지막 일차)일 때만 값이 있다
 * @param todayRest  오늘 일차가 쉬는 날인지
 * @param todayDone  오늘 일차를 완료했는지
 * @param swapId     교환 도전이면 그 교환 번호 (따라 하기는 null, M4-2)
 * @param ownRoutine 내 루틴 하기인지 (작성자가 자기 루틴을 하는 도전. 공개 숫자에 안 들어가고 후기·하트가 없음, 12-5)
 */
public record TrialSummaryResponse(
        Long id,
        Long routineId,
        String routineTitle,
        Category category,
        String categoryLabel,
        TrialMode mode,
        TrialScope scope,
        Long swapId,
        boolean ownRoutine,
        int durationDays,
        LocalDate startDate,
        LocalDate endDate,
        TrialStatus status,
        String statusLabel,
        boolean upcoming,
        Integer todayDayNo,
        boolean todayRest,
        boolean todayDone,
        int workDays,
        int doneDays,
        int achievementRate,
        LocalDateTime endedAt,
        LocalDateTime createdAt
) {

    /**
     * @param todayRecordDone 오늘 일차 기록의 완료 여부. 오늘 일차 기록이 없으면(쉬는 날·기간 밖) null
     */
    public static TrialSummaryResponse of(Trial trial, LocalDate today, Boolean todayRecordDone) {
        TrialStatus status = trial.statusOn(today);
        boolean upcoming = status == TrialStatus.ACTIVE && trial.isBeforeStart(today);
        boolean inProgress = status == TrialStatus.ACTIVE && !upcoming;

        Integer todayDayNo = inProgress ? trial.dayNoOn(today) : null;
        boolean todayRest = inProgress && todayRecordDone == null;
        boolean todayDone = inProgress && Boolean.TRUE.equals(todayRecordDone);

        // 날짜로 끝난 도전은 DB에 끝난 시각이 아직 없으므로, 마지막 일차가 끝난 순간(다음 날 0시)을 보여 준다
        LocalDateTime endedAt = trial.getEndedAt();
        if (endedAt == null && status != TrialStatus.ACTIVE) {
            endedAt = trial.getEndDate().plusDays(1).atStartOfDay();
        }

        return new TrialSummaryResponse(trial.getId(), trial.getRoutineId(), trial.getRoutineTitle(),
                trial.getCategory(), trial.getCategory().label(), trial.getMode(), trial.getScope(),
                trial.getSwapId(), trial.isOwnRoutine(), trial.getDurationDays(), trial.getStartDate(), trial.getEndDate(),
                status, statusLabel(trial, status, upcoming), upcoming, todayDayNo, todayRest, todayDone,
                trial.getWorkDays(), trial.getDoneDays(), trial.achievementRate(), endedAt, trial.getCreatedAt());
    }

    private static String statusLabel(Trial trial, TrialStatus status, boolean upcoming) {
        return switch (status) {
            case ACTIVE -> upcoming ? "예정" : "진행 중";
            case COMPLETED -> trial.getScope() == TrialScope.FULL ? "완주" : "체험 완료";
            case QUIT -> "중도 포기";
            case CANCELED -> "취소";
        };
    }
}
