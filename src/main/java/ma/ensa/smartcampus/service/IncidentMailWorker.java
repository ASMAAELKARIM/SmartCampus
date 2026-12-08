package ma.ensa.smartcampus.service;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.repository.IncidentMailRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.incident.mail-worker-enabled", matchIfMissing = true)
public class IncidentMailWorker {
    private final IncidentMailRepository messages;
    private final IncidentMailService mail;
    private final Clock clock;

    @Scheduled(fixedDelay = 5000)
    public void deliverPending() {
        for (long id : messages.pending(clock.instant(), PageRequest.of(0, 25))) {
            mail.deliver(id);
        }
    }
}
