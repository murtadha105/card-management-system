package bh.beyonmoney.cardsystem.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Stops guessing on a public page: after a few wrong tries for the same key (an address, a mobile number)
 * the key has to wait. It lives in memory, so a restart clears it, which is enough for this project.
 */
@Component
public class AttemptLimiter {

    public static final int MAX_FAILURES = 5;
    public static final Duration WINDOW = Duration.ofMinutes(15);

    private final Map<String, Deque<LocalDateTime>> failures = new ConcurrentHashMap<>();
    private final Supplier<LocalDateTime> clock;

    public AttemptLimiter() {
        this(LocalDateTime::now);
    }

    /** The clock is a parameter so the waiting time can be checked without waiting. */
    AttemptLimiter(Supplier<LocalDateTime> clock) {
        this.clock = clock;
    }

    public boolean isBlocked(String key) {
        return isBlocked(key, MAX_FAILURES);
    }

    /** Blocked once there are max events for the key inside the window. Each use can choose its own limit. */
    public boolean isBlocked(String key, int max) {
        Deque<LocalDateTime> recent = failures.get(key);
        if (recent == null) {
            return false;
        }
        synchronized (recent) {
            forgetOld(recent);
            return recent.size() >= max;
        }
    }

    /** Counts one event for the key: a wrong try, or (for a limit on how often something starts) one start. */
    public void recordFailure(String key) {
        Deque<LocalDateTime> recent = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (recent) {
            forgetOld(recent);
            recent.addLast(clock.get());
        }
    }

    /** A right answer clears the wrong ones of that key. */
    public void clear(String key) {
        failures.remove(key);
    }

    private void forgetOld(Deque<LocalDateTime> recent) {
        LocalDateTime limit = clock.get().minus(WINDOW);
        while (!recent.isEmpty() && recent.peekFirst().isBefore(limit)) {
            recent.removeFirst();
        }
    }
}
