package ma.ensa.smartcampus.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Robot qui passe chaque minute : libère les réservations sans présence confirmée (règle 4)
 * et refuse les demandes qu'aucun administrateur n'a traitées avant le début du créneau.
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.reservation.release-worker-enabled", matchIfMissing = true)
public class ReservationReleaseWorker {
    private final ReservationService reservations;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void run() {
        for (long id : reservations.dueNoShows()) {
            try {
                reservations.releaseIfAbsent(id);
            } catch (RuntimeException ex) {
                log.warn("Libération de la réservation {} impossible", id, ex);
            }
        }
        for (long id : reservations.dueExpiredRequests()) {
            try {
                reservations.expireIfUnanswered(id);
            } catch (RuntimeException ex) {
                log.warn("Expiration de la demande {} impossible", id, ex);
            }
        }
    }
}
