package ma.enset.credit.config;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ma.enset.credit.domain.CreditRequest;
import ma.enset.credit.domain.TelegramCreditService;

@Configuration
public class CreditMcpTools {
    @Bean
    ToolCallbackProvider creditTools(TelegramCreditService service) {
        return MethodToolCallbackProvider.builder().toolObjects(new Tools(service)).build();
    }

    public static class Tools {
        private final TelegramCreditService service;
        public Tools(TelegramCreditService service) { this.service = service; }

        @Tool(description = "Redeem a one-time eBank link code sent by the authenticated client from Angular")
        public String linkTelegram(@ToolParam(description = "Telegram chat ID from a verified Telegram update") long chatId,
                @ToolParam(description = "One-time link code") String code) {
            return service.redeem(chatId, code);
        }

        @Tool(description = "Submit a confirmed Telegram credit request for the verified linked client")
        public CreditSummary submitTelegramCredit(@ToolParam(description = "Telegram chat ID from a verified Telegram update") long chatId,
                @ToolParam(description = "Positive credit amount") BigDecimal amount,
                @ToolParam(description = "Duration in months, 1 to 360") int durationMonths,
                @ToolParam(description = "Stable UUID for retrying this confirmed request") String requestId) {
            return CreditSummary.from(service.submit(chatId, amount, durationMonths, requestId));
        }

        @Tool(description = "Read the status of one credit request owned by the linked Telegram client")
        public CreditSummary telegramCreditStatus(@ToolParam(description = "Telegram chat ID from a verified Telegram update") long chatId,
                @ToolParam(description = "Credit reference") String reference) {
            return CreditSummary.from(service.status(chatId, reference));
        }

        @Tool(description = "List credit requests owned by the linked Telegram client")
        public List<CreditSummary> telegramMyCredits(@ToolParam(description = "Telegram chat ID from a verified Telegram update") long chatId) {
            return service.mine(chatId).stream().map(CreditSummary::from).toList();
        }
    }

    public record CreditSummary(String reference, String status, String channel, BigDecimal amount,
            int durationMonths, String decisionReason) {
        static CreditSummary from(CreditRequest request) {
            return new CreditSummary(request.getReference(), request.getStatus().name(), request.getChannel().name(),
                    request.getAmount(), request.getDurationMonths(), request.getDecisionReason());
        }
    }
}
