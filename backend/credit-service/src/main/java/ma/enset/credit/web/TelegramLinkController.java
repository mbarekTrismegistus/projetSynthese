package ma.enset.credit.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ma.enset.credit.domain.TelegramCreditService;

@RestController
@RequestMapping("/telegram-link")
public class TelegramLinkController {
    private final TelegramCreditService service;

    public TelegramLinkController(TelegramCreditService service) { this.service = service; }

    @GetMapping
    public LinkStatus status(@AuthenticationPrincipal Jwt jwt) {
        return new LinkStatus(service.linked(jwt.getSubject()));
    }

    @PostMapping
    public TelegramCreditService.LinkCode issue(@AuthenticationPrincipal Jwt jwt) {
        return service.issue(jwt.getSubject());
    }

    public record LinkStatus(boolean linked) {}
}
