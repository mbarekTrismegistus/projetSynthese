package ma.enset.credit.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ma.enset.credit.domain.CreditRequest;
import ma.enset.credit.domain.CreditRequestService;
import ma.enset.credit.domain.CreditStatus;
import ma.enset.credit.domain.SubmissionChannel;

@RestController
@RequestMapping("/credit-requests")
public class CreditRequestController {

    private final CreditRequestService service;

    public CreditRequestController(CreditRequestService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreditResponse submit(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SubmitCreditRequest request) {
        return CreditResponse.from(service.submit(jwt.getSubject(), request.amount(), request.durationMonths(),
                SubmissionChannel.ANGULAR));
    }

    @GetMapping("/mine")
    public List<CreditResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(jwt.getSubject()).stream().map(CreditResponse::from).toList();
    }

    @GetMapping
    public List<CreditResponse> list(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.list(from, to).stream().map(CreditResponse::from).toList();
    }

    @GetMapping("/dashboard")
    public CreditRequestService.Dashboard dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.dashboard(from, to);
    }

    @GetMapping("/{reference}")
    public CreditResponse get(@PathVariable String reference) {
        return CreditResponse.from(service.get(reference));
    }

    @PostMapping("/{reference}/decision")
    public CreditResponse decide(@PathVariable String reference, @Valid @RequestBody DecideCreditRequest request) {
        return CreditResponse.from(service.decide(reference, request.decision(), request.reason()));
    }

    public record SubmitCreditRequest(@NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount,
            @Min(1) @Max(360) int durationMonths) {
    }

    public record DecideCreditRequest(@NotNull CreditStatus decision, @NotBlank @Size(max = 1000) String reason) {
    }

    public record CreditResponse(String reference, String customerSubject, BigDecimal amount, int durationMonths,
            SubmissionChannel channel, CreditStatus status, Instant submittedAt, Instant decidedAt, String decisionReason) {
        static CreditResponse from(CreditRequest request) {
            return new CreditResponse(request.getReference(), request.getCustomerSubject(), request.getAmount(),
                    request.getDurationMonths(), request.getChannel(), request.getStatus(), request.getSubmittedAt(),
                    request.getDecidedAt(), request.getDecisionReason());
        }
    }
}
