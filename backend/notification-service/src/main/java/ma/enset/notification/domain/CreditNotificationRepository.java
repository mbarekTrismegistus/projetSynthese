package ma.enset.notification.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditNotificationRepository extends JpaRepository<CreditNotification, String> {

    List<CreditNotification> findByCustomerSubjectOrderByCreatedAtDesc(String customerSubject);
}
