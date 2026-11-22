package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.AccessRequestService;
import bh.beyonmoney.cardsystem.service.NotificationService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The bell of every staff screen. The page asks for the list now and then, and opens a line with a post. */
@Controller
public class NotificationController {

    private final NotificationService service;
    private final AccessRequestService accessRequests;

    public NotificationController(NotificationService service, AccessRequestService accessRequests) {
        this.service = service;
        this.accessRequests = accessRequests;
    }

    @GetMapping("/notifications")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> list(Authentication auth) {
        List<NotificationService.Item> items = service.latest(auth.getName());
        Map<String, Object> body = new HashMap<>();
        body.put("unread", service.unreadCount(auth.getName()));
        body.put("items", items);
        // Only for the System Admin: the number on "Access requests" in the menu follows the bell, without a page reload.
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_SYSTEM_ADMIN"));
        if (admin) {
            body.put("pendingAccess", accessRequests.countPending());
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    /** Marks the line as read and answers with the page to go to. */
    @PostMapping("/notifications/{id}/open")
    @ResponseBody
    public ResponseEntity<Map<String, String>> open(@PathVariable UUID id, Authentication auth) {
        try {
            return ResponseEntity.ok(Map.of("url", service.open(id, auth.getName())));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/notifications/clear")
    @ResponseBody
    public ResponseEntity<Void> clear(Authentication auth) {
        service.clear(auth.getName());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/notifications/read-all")
    @ResponseBody
    public ResponseEntity<Void> readAll(Authentication auth) {
        service.readAll(auth.getName());
        return ResponseEntity.noContent().build();
    }
}
