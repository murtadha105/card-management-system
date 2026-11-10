package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.chat.ChatHub;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.MessageSender;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Tells the customer in the chat when a request is finished, not approved, or waits for the customer.
 * It only speaks while the chat is still open: a customer who left finds the answer on the status page.
 */
@Service
public class RequestNoticeService {

    private static final Logger log = LoggerFactory.getLogger(RequestNoticeService.class);

    private final CardRequestRepository requests;
    private final ChatSessionRepository chats;
    private final ChatMessageService messages;
    private final ChatHub hub;

    public RequestNoticeService(CardRequestRepository requests,
                                ChatSessionRepository chats,
                                ChatMessageService messages,
                                ChatHub hub) {
        this.requests = requests;
        this.chats = chats;
        this.messages = messages;
        this.hub = hub;
    }

    /**
     * Returns true when a message was sent into the chat. The request is already decided when this runs,
     * so a problem with the chat is logged and never turns into an error for the employee.
     */
    public boolean tellCustomer(String requestNo) {
        try {
            return send(requestNo);
        } catch (RuntimeException e) {
            log.warn("Could not tell the customer about request {}: {}", requestNo, e.getMessage());
            return false;
        }
    }

    boolean send(String requestNo) {
        CardRequest request = requests.findByRequestNo(requestNo).orElse(null);
        if (request == null || !worthTelling(request.getStatus())) {
            return false;
        }
        ChatSession chat = chats.findById(request.getChatId()).orElse(null);
        if (chat == null || chat.getStatus() != ChatStatus.ACTIVE) {
            return false;
        }
        String text = CustomerRequestTexts.chatNotice(request.getRequestNo(), request.getRequestType(), request.getStatus(), request.getDecisionReason());
        return messages.post(chat.getChatNumber(), MessageSender.SYSTEM, null, text)
                .map(message -> {
                    hub.broadcastMessage(chat.getChatNumber(), message);
                    return true;
                })
                .orElse(false);
    }

    /** Opening a request for review is not news for the customer; the end of it, or a wait on them, is. */
    private boolean worthTelling(RequestStatus status) {
        return status == RequestStatus.EXECUTED || status == RequestStatus.REJECTED
                || status == RequestStatus.WAITING_FOR_BALANCE;
    }
}
