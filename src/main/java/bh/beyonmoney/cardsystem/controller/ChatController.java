package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.ChatService;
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

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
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
        model.addAttribute("chat", chatService.find(chatNumber)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "chat";
    }
}