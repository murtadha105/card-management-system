package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.ActiveChatRow;
import bh.beyonmoney.cardsystem.service.ChatService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;

/**
 * Gives every support-agent page the chats this agent has accepted and not ended,
 * so the side menu can show a "chat in progress" button that leads back to the chat.
 */
@ControllerAdvice(assignableTypes = {AgentController.class, AgentChatController.class,
        VerificationController.class, AgentRequestsController.class})
public class AgentModelAdvice {

    private final ChatService chatService;

    public AgentModelAdvice(ChatService chatService) {
        this.chatService = chatService;
    }

    @ModelAttribute("myActiveChats")
    public List<ActiveChatRow> myActiveChats(Authentication authentication) {
        if (authentication == null) {
            return List.of();
        }
        boolean agent = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SUPPORT_AGENT"));
        return agent ? chatService.activeFor(authentication.getName()) : List.of();
    }
}
