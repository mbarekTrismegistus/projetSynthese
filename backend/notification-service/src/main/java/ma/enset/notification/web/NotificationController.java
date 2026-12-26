package ma.enset.notification.web;

import java.util.List;

import ma.enset.notification.domain.CreditNotification;
import ma.enset.notification.domain.CreditNotificationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private final CreditNotificationService service;

    public NotificationController(CreditNotificationService service) {
        this.service = service;
    }

    @GetMapping("/mine")
    public List<CreditNotification> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(jwt.getSubject());
    }
}
