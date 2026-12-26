package ma.enset.credit.domain;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TelegramLinkRepository extends JpaRepository<TelegramLink, String> {
    Optional<TelegramLink> findByCodeHash(String codeHash);
    Optional<TelegramLink> findByChatId(Long chatId);
}
