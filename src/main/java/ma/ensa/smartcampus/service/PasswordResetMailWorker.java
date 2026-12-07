package ma.ensa.smartcampus.service;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.repository.PasswordResetRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.registration.mail-worker-enabled", matchIfMissing = true)
public class PasswordResetMailWorker {
    private final PasswordResetRepository resets;
    private final PasswordResetMailService mail;
    private final Clock clock;

    @Scheduled(fixedDelay = 5000)
    public void deliverPending() {
        for (long id : resets.dueForMail(clock.instant(), PageRequest.of(0, 25))) {
            mail.deliver(id);
        }
    }
}
