package ma.ensa.smartcampus.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Règles automatiques de réservation (SC-33). Les seuils viennent de application.properties
 * pour pouvoir être ajustés sans modifier le code.
 */
@Component
public class BookingPolicy {
    private final Clock clock;
    private final int studentWeeklyHours;
    private final int studentMaxUpcoming;
    private final int studentHorizonDays;
    private final int teacherHorizonDays;
    private final int priorityNoticeHours;
    private final int checkInMinutes;

    public BookingPolicy(Clock clock,
            @Value("${app.reservation.etudiant.heures-par-semaine:8}") int studentWeeklyHours,
            @Value("${app.reservation.etudiant.reservations-a-venir:3}") int studentMaxUpcoming,
            @Value("${app.reservation.etudiant.horizon-jours:14}") int studentHorizonDays,
            @Value("${app.reservation.enseignant.horizon-jours:60}") int teacherHorizonDays,
            @Value("${app.reservation.priorite.preavis-heures:24}") int priorityNoticeHours,
            @Value("${app.reservation.presence.delai-minutes:15}") int checkInMinutes) {
        this.clock = clock;
        this.studentWeeklyHours = studentWeeklyHours;
        this.studentMaxUpcoming = studentMaxUpcoming;
        this.studentHorizonDays = studentHorizonDays;
        this.teacherHorizonDays = teacherHorizonDays;
        this.priorityNoticeHours = priorityNoticeHours;
        this.checkInMinutes = checkInMinutes;
    }

    public LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), RoomPeriods.CAMPUS);
    }

    /** Règle 1 : on ne réserve pas trop longtemps à l'avance. */
    public void requireWithinHorizon(boolean teacher, LocalDateTime debut) {
        int days = teacher ? teacherHorizonDays : studentHorizonDays;
        if (debut.toLocalDate().isAfter(now().toLocalDate().plusDays(days))) {
            throw new RequeteInvalideException("Vous pouvez réserver au plus " + days + " jours à l’avance.");
        }
    }

    /** Règle 1 : raison de mise en attente si le quota étudiant est dépassé, sinon null. */
    public String studentQuotaExcess(long upcomingAfterBooking, Duration weekTotalAfterBooking) {
        if (upcomingAfterBooking > studentMaxUpcoming) {
            return "Plus de " + studentMaxUpcoming + " réservations à venir : demande soumise à validation.";
        }
        if (weekTotalAfterBooking.compareTo(Duration.ofHours(studentWeeklyHours)) > 0) {
            return "Plus de " + studentWeeklyHours + " h réservées sur la semaine : demande soumise à validation.";
        }
        return null;
    }

    /** Règle 3 : un enseignant ne remplace un étudiant que suffisamment tôt. */
    public boolean teacherMayReplaceStudents(boolean teacher, LocalDateTime debut) {
        return teacher && debut != null && debut.isAfter(now().plusHours(priorityNoticeHours));
    }

    public ConflitException lateReplacement() {
        return new ConflitException("Cette salle est réservée par un étudiant. La priorité enseignant n’est possible que plus de "
                + priorityNoticeHours + " h avant le début.");
    }

    /** Règle 4 : la présence se confirme autour de l'heure de début. */
    public boolean checkInOpen(LocalDateTime debut) {
        var now = now();
        return !now.isBefore(debut.minusMinutes(checkInMinutes)) && !now.isAfter(debut.plusMinutes(checkInMinutes));
    }

    public LocalDateTime checkInDeadline(LocalDateTime now) {
        return now.minusMinutes(checkInMinutes);
    }

    public int checkInMinutes() {
        return checkInMinutes;
    }

    public int studentWeeklyHours() {
        return studentWeeklyHours;
    }

    public int studentMaxUpcoming() {
        return studentMaxUpcoming;
    }

    public int horizonDays(boolean teacher) {
        return teacher ? teacherHorizonDays : studentHorizonDays;
    }
}
