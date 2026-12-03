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
import ma.ensa.smartcampus.model.ReservationEvent;
import ma.ensa.smartcampus.model.Room;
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
        return schedule(new Reservation(), lockRoom(request.salleId()), request, email);
    }

    @Transactional
    public ReservationDetails update(long id, ReservationRequest request, String email) {
        RoomPeriods.requireBookable(request.debut(), request.fin());
        long sourceId = ownedRoomId(id, email);
        long targetId = request.salleId();
        // Un ordre stable évite les interblocages lorsque deux réservations échangent de salle.
        var first = lockRoom(Math.min(sourceId, targetId));
        var last = sourceId == targetId ? first : lockRoom(Math.max(sourceId, targetId));
        var booking = ownedAfterLock(id, email, sourceId);
        if (booking.isAnnulee()) throw new ConflitException("Cette réservation a été annulée.");
        requireUpcoming(booking);
        if (sourceId == targetId && booking.getDebut().equals(request.debut()) && booking.getFin().equals(request.fin())) {
            return details(booking);
        }
        return schedule(booking, first.getId() == targetId ? first : last, request, email);
    }

    @Transactional
    public void cancel(long id, String email) {
        long sourceId = ownedRoomId(id, email);
        lockRoom(sourceId);
        var booking = ownedAfterLock(id, email, sourceId);
        if (booking.isAnnulee()) return;
        requireUpcoming(booking);
        booking.setAnnulee(true);
        mail.enqueue(booking, ReservationEvent.ANNULATION);
    }

    private Room lockRoom(long id) {
        return rooms.lockForScheduling(id)
                .orElseThrow(() -> new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE));
    }

    private long ownedRoomId(long id, String email) {
        return reservations.ownedRoomId(id, email)
                .orElseThrow(() -> new RessourceIntrouvableException("Réservation introuvable."));
    }

    private Reservation ownedAfterLock(long id, String email, long expectedRoom) {
        var booking = reservations.findByIdAndTitulaireEmail(id, email)
                .orElseThrow(() -> new RessourceIntrouvableException("Réservation introuvable."));
        if (booking.getRoom().getId() != expectedRoom) {
            throw new ConflitException("La réservation a changé de salle. Actualisez la liste.");
        }
        return booking;
    }

    private void requireUpcoming(Reservation booking) {
        if (!booking.getDebut().isAfter(now())) throw new ConflitException("Cette réservation a déjà commencé.");
    }

    private ReservationDetails schedule(Reservation booking, Room room, ReservationRequest request, String email) {
        var actor = users.lockForLogin(email, AccountStatus.ACTIF)
                .orElseThrow(() -> new AccessDeniedException("Compte inactif."));
        var profile = Hibernate.getClass(actor);
        boolean teacher = profile == Enseignant.class;
        if (!teacher && profile != Etudiant.class) throw new AccessDeniedException("Profil non autorisé.");
        if (actor.getEmailVerifiedAt() == null) {
            throw new ConflitException("Vérifiez votre adresse universitaire avant de réserver.");
        }
        if (!request.debut().isAfter(now())) {
            throw new RequeteInvalideException("Le début du créneau doit être à venir.");
        }
        if (blocks.overlapsRoom(room, request.debut(), request.fin())) {
            throw new ConflitException("Cette salle est bloquée sur ce créneau.");
        }
        var conflicts = reservations.conflicting(room.getId(), request.debut(), request.fin()).stream()
                .filter(other -> !other.getId().equals(booking.getId())).toList();
        if (!conflicts.isEmpty() && (!teacher || conflicts.stream()
                .anyMatch(r -> Hibernate.getClass(r.getTitulaire()) != Etudiant.class))) {
            throw new ConflitException("Cette salle est déjà réservée sur ce créneau.");
        }
        for (var replaced : conflicts) {
            replaced.setAnnulee(true);
            mail.enqueue(replaced, ReservationEvent.PRIORITE);
        }
        var event = booking.getId() == null ? ReservationEvent.CONFIRMATION : ReservationEvent.MODIFICATION;
        booking.setRoom(room);
        booking.setTitulaire(actor);
        booking.setDebut(request.debut());
        booking.setFin(request.fin());
        reservations.save(booking);
        mail.enqueue(booking, event);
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
