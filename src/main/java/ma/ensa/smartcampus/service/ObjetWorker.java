package ma.ensa.smartcampus.service;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.repository.ObjetMailRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Envoi des courriels LOST et clôture quotidienne des annonces de plus de 90 jours (SC-57). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.lost.worker-enabled", matchIfMissing = true)
public class ObjetWorker {
    private final ObjetMailRepository messages;
    private final ObjetMailService mail;
    private final ObjetService objets;
    private final Clock clock;

    @Scheduled(fixedDelay = 5000)
    public void deliverPending() {
        for (long id : messages.pending(clock.instant(), PageRequest.of(0, 25))) {
            mail.deliver(id);
        }
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Africa/Casablanca")
    public void closeExpired() {
        objets.closeExpired();
    }
}
