package ma.enset.credit.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, String>, JpaSpecificationExecutor<CreditRequest> {

    java.util.Optional<CreditRequest> findByTelegramRequestId(String telegramRequestId);

    List<CreditRequest> findByCustomerSubjectOrderBySubmittedAtDesc(String customerSubject);
}
