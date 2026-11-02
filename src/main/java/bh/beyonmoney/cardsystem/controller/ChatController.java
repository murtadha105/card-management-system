package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.ChatRatingService;
import bh.beyonmoney.cardsystem.service.ChatService;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ChatController {

    private final ChatService chatService;
    private final ChatRatingService chatRatingService;

    public ChatController(ChatService chatService, ChatRatingService chatRatingService) {
        this.chatService = chatService;
        this.chatRatingService = chatRatingService;
    }

    @GetMapping("/chat/start")
    public String startPage() {
        return "chat-start";
    }

    @PostMapping("/chat/start")
    public String start(@RequestParam String name,
                        @RequestParam String cpr,
                        @RequestParam String phone,
                        @RequestParam(required = false) String topic,
                        RedirectAttributes redirect) {
        try {
            String chatNumber = chatService.start(name, cpr, phone, topic);
            return "redirect:/chat/" + chatNumber;
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
           // return "redirect:/chat/start";
            return "redirect:/chat/start";

        }

    }

    @GetMapping("/chat/{chatNumber}")
    public String chat(@PathVariable String chatNumber, Model model) {
        ChatSession chat = chatService.find(chatNumber)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("chat", chat);
        model.addAttribute("canRate", chatRatingService.canRate(chat));
        return "chat";
    }

    /** The optional rating after the chat ended. Skipping it simply means never posting this form. */
    @PostMapping("/chat/{chatNumber}/rating")
    public String rate(@PathVariable String chatNumber,
                       @RequestParam int stars,
                       @RequestParam(required = false) String comment,
                       RedirectAttributes redirect) {
        try {
            chatRatingService.rate(chatNumber, stars, comment);
            redirect.addFlashAttribute("thanks", "Thank you for your feedback.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("ratingError", e.getMessage());
        }
        return "redirect:/chat/" + chatNumber;
    }
}