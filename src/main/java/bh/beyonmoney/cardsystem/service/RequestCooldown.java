package bh.beyonmoney.cardsystem.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A short wait between two requests of the same kind from the same email, for the public forms
 * (forgot password, account locked). It protects the mail server and the System Admin from repeated clicks.
 * It counts every email, known or unknown, so the answer never tells anyone whether an account exists.
 * The waits are kept in memory: they restart with the application, which is enough for one server.
 */
@Component
public class RequestCooldown {

    /** Above this many entries the finished waits are removed, so the memory cannot grow without limit. */
    private static final int CLEAN_ABOVE = 5000;

    private final Clock clock;
    private final Duration wait;
    private final ConcurrentHashMap<String, Instant> last = new ConcurrentHashMap<>();

    @Autowired
    public RequestCooldown() {
        this(Clock.systemUTC(), Duration.ofMinutes(2));
    }

    public RequestCooldown(Clock clock, Duration wait) {
        this.clock = clock;
        this.wait = wait;
    }

    /**
     * True when the request may go on, and the wait starts now. False when the same email sent the same kind of
     * request less than the wait ago; a refused request does not restart the wait.
     */
    public boolean tryAcquire(String kind, String email) {
        Instant now = clock.instant();
        if (last.size() > CLEAN_ABOVE) {
            last.values().removeIf(t -> t.plus(wait).isBefore(now));
        }
        String key = kind + ":" + (email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
        boolean[] allowed = {false};
        last.compute(key, (k, previous) -> {
            if (previous == null || !previous.plus(wait).isAfter(now)) {
                allowed[0] = true;
                return now;
            }
            return previous;
        });
        return allowed[0];
    }
}
