package kr.ac.jbnu.ath.webserviceproject202117321.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 테스트용 시계. 원하는 시각으로 맞추거나 앞으로 돌릴 수 있다.
 * 예: 토큰 만료 테스트에서 2시간 1분 뒤로 돌린 다음 요청을 보낸다.
 */
public class MutableClock extends Clock {

    private final AtomicReference<Instant> now;
    private final ZoneId zone;

    public MutableClock(LocalDateTime start, ZoneId zone) {
        this.zone = zone;
        this.now = new AtomicReference<>(start.atZone(zone).toInstant());
    }

    private MutableClock(Instant start, ZoneId zone) {
        this.zone = zone;
        this.now = new AtomicReference<>(start);
    }

    public void setTo(LocalDateTime localDateTime) {
        now.set(localDateTime.atZone(zone).toInstant());
    }

    public void advance(Duration duration) {
        now.updateAndGet(instant -> instant.plus(duration));
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new MutableClock(now.get(), zone);
    }

    @Override
    public Instant instant() {
        return now.get();
    }
}
