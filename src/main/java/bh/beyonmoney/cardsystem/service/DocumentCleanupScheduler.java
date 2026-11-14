package bh.beyonmoney.cardsystem.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Once an hour, deletes customer photos that are older than the keeping time (30 days by default). */
@Component
public class DocumentCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(DocumentCleanupScheduler.class);

    private final ChatDocumentService documents;

    public DocumentCleanupScheduler(ChatDocumentService documents) {
        this.documents = documents;
    }

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 120_000)
    public void run() {
        try {
            int deleted = documents.deleteOld();
            if (deleted > 0) {
                log.info("Customer photos deleted after the keeping time: {}", deleted);
            }
        } catch (RuntimeException e) {
            log.warn("The check for old customer photos failed: {}", e.getMessage());
        }
    }
}
