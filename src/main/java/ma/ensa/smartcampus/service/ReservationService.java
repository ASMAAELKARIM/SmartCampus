package ma.ensa.smartcampus.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.ReservationDetails;
import ma.ensa.smartcampus.dto.ReservationRequest;
import ma.ensa.smartcampus.entity.*;
import ma.ensa.smartcampus.exception.*;
import ma.ensa.smartcampus.model.Reservation;
import ma.ensa.smartcampus.repository.*;
import org.hibernate.Hibernate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationService {
    private final RoomRepository rooms;
    private final RoomBlockRepository blocks;
    private final UserRepository users;
    private final ReservationRepository reservations;
    private final ReservationMailService mail;
    private final Clock clock;

    @Transactional
    public ReservationDetails create(ReservationRequest request, String email) {
        RoomPeriods.requireBookable(request.debut(), request.fin());
        var room = rooms.lockForScheduling(request.salleId())
                .orElseThrow(() -> new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE));
        var actor = users.lockForLogin(email, AccountStatus.ACTIF)
                .orElseThrow(() -> new AccessDeniedException("Compte inactif."));
        boolean teacher = actor instanceof Enseignant;
        if (!teacher && !(actor instanceof Etudiant)) throw new AccessDeniedException("Profil non autorisé.");
        if (actor.getEmailVerifiedAt() == null) {
            throw new ConflitException("Vérifiez votre adresse universitaire avant de réserver.");
        }
        if (!request.debut().isAfter(now())) {
            throw new RequeteInvalideException("Le début du créneau doit être à venir.");
        }
        if (blocks.overlapsRoom(room, request.debut(), request.fin())) {
            throw new ConflitException("Cette salle est bloquée sur ce créneau.");
        }
        var conflicts = reservations.conflicting(room.getId(), request.debut(), request.fin());
        if (!conflicts.isEmpty() && (!teacher || conflicts.stream()
                .anyMatch(r -> Hibernate.getClass(r.getTitulaire()) != Etudiant.class))) {
            throw new ConflitException("Cette salle est déjà réservée sur ce créneau.");
        }
        for (var replaced : conflicts) {
            replaced.setAnnulee(true);
            mail.enqueue(replaced);
        }
        var booking = new Reservation();
        booking.setRoom(room);
        booking.setTitulaire(actor);
        booking.setDebut(request.debut());
        booking.setFin(request.fin());
        reservations.save(booking);
        mail.enqueue(booking);
        return details(booking);
    }

    public List<ReservationDetails> timetable(String email) {
        return reservations.findByTitulaireEmailAndAnnuleeFalseAndFinAfterOrderByDebut(email, now())
                .stream().map(this::details).toList();
    }

    public ReservationDetails get(long id, String email) {
        return reservations.findByIdAndTitulaireEmail(id, email).map(this::details)
                .orElseThrow(() -> new RessourceIntrouvableException("Réservation introuvable."));
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), RoomPeriods.CAMPUS);
    }

    private ReservationDetails details(Reservation r) {
        var room = r.getRoom();
        return new ReservationDetails(r.getId(), room.getId(), room.getNom(), room.getBatiment(),
                r.getDebut(), r.getFin(), r.isAnnulee());
    }
}
