package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.chat.ChatHub;
import bh.beyonmoney.cardsystem.service.BlockedCardService;
import bh.beyonmoney.cardsystem.service.ChatMessageService;
import bh.beyonmoney.cardsystem.service.ChatQueueRow;
import bh.beyonmoney.cardsystem.service.ChatService;
import bh.beyonmoney.cardsystem.staff.MessageSender;
import bh.beyonmoney.cardsystem.service.ChatWorkspace;
import bh.beyonmoney.cardsystem.service.CustomerService;
import bh.beyonmoney.cardsystem.service.RequestService;
import bh.beyonmoney.cardsystem.service.VerifiedCustomers;
import bh.beyonmoney.cardsystem.staff.RequestType;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class AgentChatController {

    private final ChatService chatService;
    private final CustomerService customerService;
    private final VerifiedCustomers verifiedCustomers;
    private final ChatMessageService messageService;
    private final ChatHub hub;
    private final RequestService requestService;
    private final BlockedCardService blockedCardService;
    private bh.beyonmoney.cardsystem.service.ChatDocumentService chatDocumentService;

    /** The customer photos (set by Spring; the constructor is left as it was). */
    @org.springframework.beans.factory.annotation.Autowired
    public void setChatDocumentService(bh.beyonmoney.cardsystem.service.ChatDocumentService chatDocumentService) {
        this.chatDocumentService = chatDocumentService;
    }

    public AgentChatController(ChatService chatService,
                               CustomerService customerService,
                               VerifiedCustomers verifiedCustomers,
                               ChatMessageService messageService,
                               ChatHub hub,
                               RequestService requestService,
                               BlockedCardService blockedCardService) {
        this.blockedCardService = blockedCardService;
        this.chatService = chatService;
        this.customerService = customerService;
        this.verifiedCustomers = verifiedCustomers;
        this.messageService = messageService;
        this.hub = hub;
        this.requestService = requestService;
    }

    @GetMapping("/agent/chats")
    public String chats(Authentication authentication, Model model) {
        model.addAttribute("active", chatService.activeFor(authentication.getName()));
        model.addAttribute("ended", chatService.endedFor(authentication.getName()));
        model.addAttribute("waiting", chatService.waiting());
        model.addAttribute("activePage", "chats");
        return "agent-chats";
    }

    @GetMapping("/agent/chats/waiting")
    @ResponseBody   //to update the page with no refresh
    public List<ChatQueueRow> waiting() {
        return chatService.waiting();
    }

    @PostMapping("/agent/chats/{chatNumber}/accept")
    public String accept(@PathVariable String chatNumber,
                         Authentication authentication,
                         RedirectAttributes redirect) {
        if (chatService.accept(chatNumber, authentication.getName())) {
            announce(chatNumber, "A support agent has joined the chat.", "ACTIVE");
            return "redirect:/agent/chats/" + chatNumber;
        }
        redirect.addFlashAttribute("error", "This chat was just accepted by another agent");
        return "redirect:/agent/chats";
    }

    @PostMapping("/agent/chats/{chatNumber}/reject")
    public String reject(@PathVariable String chatNumber,
                         Authentication authentication,
                         RedirectAttributes redirect) {
        if (chatService.reject(chatNumber, authentication.getName())) {
            announce(chatNumber, "We could not find a customer record for these details. "
                    + "Please contact the bank or visit a branch.", "ENDED");
        } else {
            redirect.addFlashAttribute("error", "This chat could not be rejected");
        }
        return "redirect:/agent/chats";
    }

    @GetMapping("/agent/chats/{chatNumber}")
    public String workspace(@PathVariable String chatNumber,
                            @RequestParam(required = false) String tab,
                            Authentication authentication,
                            HttpSession session,
                            Model model) {
        // A link may open a given tab (for example the requests tab), unless a redirect already chose one.
        if (tab != null && List.of("details", "verify", "customer", "requests").contains(tab)
                && !model.containsAttribute("tab")) {
            model.addAttribute("tab", tab);
        }
        ChatWorkspace chat = chatService.workspace(chatNumber, authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean verified = verifiedCustomers.isVerified(session, "chat:" + chatNumber);

        model.addAttribute("chat", chat);
        model.addAttribute("verified", verified);
        if (chat.customerRef() != null && !verified)
        {
            model.addAttribute("facts", customerService.verificationFacts(chat.customerRef()).orElse(null));
        }

        if (chat.customerRef() != null && verified)
        {
            model.addAttribute("customer", customerService.view(chat.customerRef()).orElse(null));
        }

        model.addAttribute("requests", verified ? requestService.forCustomer(chatNumber) : List.of());
        model.addAttribute("documents", chatDocumentService == null ? List.of()
                : chatDocumentService.forChat(chatNumber, authentication.getName()));
        model.addAttribute("activePage", "chats");
        return "agent-chat";
    }

    /** Why an automatically blocked card was blocked: the facts, never the rule limits. */
    @GetMapping("/agent/chats/{chatNumber}/cards/{cardRef}/blocked")
    public String blockedCard(@PathVariable String chatNumber,
                              @PathVariable String cardRef,
                              Authentication authentication,
                              HttpSession session,
                              Model model,
                              RedirectAttributes redirect) {
        redirect.addFlashAttribute("tab", "customer");
        if (!verifiedCustomers.isVerified(session, "chat:" + chatNumber)) {
            redirect.addFlashAttribute("cardError", "Verify the customer before viewing a card");
            return "redirect:/agent/chats/" + chatNumber;
        }
        try {
            model.addAttribute("b", blockedCardService.view(chatNumber, authentication.getName(), cardRef));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("cardError", e.getMessage());
            return "redirect:/agent/chats/" + chatNumber;
        }
        model.addAttribute("activePage", "chats");
        return "agent-blocked-card";
    }

    @PostMapping("/agent/chats/{chatNumber}/end")
    public String end(@PathVariable String chatNumber,
                      @RequestParam(defaultValue = "completed") String reason,
                      Authentication authentication) {
        String label = "failed".equals(reason) ? "failed verification" : "completed";
        if (chatService.end(chatNumber, authentication.getName(), label)) {
            announce(chatNumber, "The chat has ended.", "ENDED");
        }
        return "redirect:/agent/chats";
    }

@PostMapping("/agent/chats/{chatNumber}/freeze")
public String freezeCard(@PathVariable String chatNumber,
@RequestParam String cardRef,
@RequestParam String reason,
Authentication authentication,
HttpSession session,
RedirectAttributes redirect) {
        redirect.addFlashAttribute("tab", "customer");
        if (!verifiedCustomers.isVerified(session, "chat:" + chatNumber)) {
            redirect.addFlashAttribute("cardError", "Verify the customer before freezing a card");
            return "redirect:/agent/chats/" + chatNumber;
          }
        try {
            requestService.freeze(chatNumber, authentication.getName(), cardRef, reason);
            redirect.addFlashAttribute("cardOk", "The card was frozen");
            announce(chatNumber, "For your security, your card was frozen. "
                    + "Our team will contact you about the next steps.", "ACTIVE");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("cardError", e.getMessage());
        }
        return "redirect:/agent/chats/" + chatNumber;
    }

    @PostMapping("/agent/chats/{chatNumber}/requests")
    public String createRequest(@PathVariable String chatNumber,
                                @RequestParam String cardRef,
                                @RequestParam RequestType type,
                                @RequestParam String reason,
                                @RequestParam(required = false) String category,
                                @RequestParam(required = false) List<java.util.UUID> documentIds,
                                Authentication authentication,
                                HttpSession session,
                                RedirectAttributes redirect) {
        redirect.addFlashAttribute("tab", "requests");
        if (!verifiedCustomers.isVerified(session, "chat:" + chatNumber)) {
            redirect.addFlashAttribute("requestError", "Verify the customer before creating a request");
            return "redirect:/agent/chats/" + chatNumber;
        }
        try {

            //request service CREATE  and send it to the suitable department
            var request = requestService.create(chatNumber, authentication.getName(), cardRef, type, reason, category);
            int photos = chatDocumentService == null ? 0
                    : chatDocumentService.attach(chatNumber, authentication.getName(), request.getId(), documentIds);
            redirect.addFlashAttribute("requestOk",
                    "Request " + request.getRequestNo() + " was sent to " + request.getOwnerTeam()
                            + (photos > 0 ? " with " + photos + (photos == 1 ? " photo" : " photos") : ""));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("requestError", e.getMessage());
        }
        return "redirect:/agent/chats/" + chatNumber;
    }

    @PostMapping("/agent/chats/{chatNumber}/refund")
    public String requestRefund(@PathVariable String chatNumber,
                                @RequestParam String txReference,
                                @RequestParam String reason,
                                Authentication authentication,
                                HttpSession session,
                                RedirectAttributes redirect) {
        redirect.addFlashAttribute("tab", "customer");
        if (!verifiedCustomers.isVerified(session, "chat:" + chatNumber)) {
            redirect.addFlashAttribute("cardError", "Verify the customer before requesting a refund");
            return "redirect:/agent/chats/" + chatNumber;
        }
        try {
            var request = requestService.createRefund(chatNumber, authentication.getName(), txReference, reason);
            redirect.addFlashAttribute("cardOk", "Refund request " + request.getRequestNo() + " was sent to the Cards team");
            announce(chatNumber, "We asked our Cards team to refund your payment. "
                    + "Your request number is " + request.getRequestNo() + ".", "ACTIVE");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("cardError", e.getMessage());
        }
        return "redirect:/agent/chats/" + chatNumber;
    }

    private void announce(String chatNumber, String text, String status) {
        messageService.post(chatNumber, MessageSender.SYSTEM, null, text)
                .ifPresent(message -> hub.broadcastMessage(chatNumber, message));
        hub.broadcastState(chatNumber, status);
    }
}
