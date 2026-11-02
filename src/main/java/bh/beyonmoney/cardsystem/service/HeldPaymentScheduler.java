package bh.beyonmoney.cardsystem.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Checks every minute which held payments have reached their return time. */
@Component
public class HeldPaymentScheduler {

    private static final Logger log = LoggerFactory.getLogger(HeldPaymentScheduler.class);

    private final HeldPaymentService heldPaymentService;

    public HeldPaymentScheduler(HeldPaymentService heldPaymentService) {
        this.heldPaymentService = heldPaymentService;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 20_000)
    public void run() {
        try {
            int moved = heldPaymentService.processDue();
            if (moved > 0) {
                log.info("Held payments handled: {}", moved);
            }
        } catch (RuntimeException e) {
            // The next minute tries again; one failure must not stop the schedule.
            log.warn("Held payment check failed: {}", e.getMessage());
        }
    }
}
