package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import ma.ensa.smartcampus.dto.ReservationRequest;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import ma.ensa.smartcampus.model.ReservationEvent;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.StatutReservation;
import ma.ensa.smartcampus.repository.*;
import ma.ensa.smartcampus.service.AccountCreationService;
import ma.ensa.smartcampus.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Règles SC-33 : quotas, cas exceptionnels, décisions administrateur et présence. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:reservation-rules;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ReservationRulesIntegrationTest {
    static final ZoneId CAMPUS = ZoneId.of("Africa/Casablanca");
    @Autowired ReservationService bookings;
    @Autowired AccountCreationService accounts;
    @Autowired UserRepository users;
    @Autowired RoomRepository rooms;
    @Autowired ReservationRepository rows;
    @Autowired ReservationMailRepository notifications;
    @Autowired MockMvc mvc;
    @MockBean JavaMailSender smtp;
    Room room;
    String student;
    String teacher;
    final LocalDateTime monday = LocalDate.now(CAMPUS).plusDays(2)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).atTime(8, 0);

    @BeforeEach
    void setup() {
        var suffix = UUID.randomUUID().toString();
        student = "student-" + suffix + "@usms.ac.ma";
        teacher = "teacher-" + suffix + "@usms.ac.ma";
        activate(accounts.student(student, "test", "Test", "Etudiant", suffix, "Sciences"));
        activate(accounts.teacher(teacher, "test", "Test", "Enseignant", suffix, "Sciences"));
        room = new Room("B201", 30, Set.of());
        room.setBatiment(suffix);
        rooms.saveAndFlush(room);
    }

    private void activate(Utilisateur user) {
        user.setStatus(AccountStatus.ACTIF);
        user.setEmailVerifiedAt(Instant.now());
        users.saveAndFlush(user);
    }

    private ReservationRequest on(int day, int from, int to) {
        return new ReservationRequest(room.getId(), monday.plusDays(day).plusHours(from), monday.plusDays(day).plusHours(to));
    }

    private boolean mailed(long id, ReservationEvent event) {
        return notifications.findAll().stream()
                .anyMatch(m -> m.getReservation().getId() == id && m.getEvenement() == event);
    }

    /** Déplace un créneau directement en base pour simuler le passage du temps. */
    private void moveTo(long id, LocalDateTime debut, LocalDateTime fin) {
        var row = rows.findById(id).orElseThrow();
        row.setDebut(debut);
        row.setFin(fin);
        rows.saveAndFlush(row);
    }

    @Test
    void studentWithinQuotaIsConfirmedAndExtraHoursWaitForAnAdmin() throws Exception {
        assertEquals(StatutReservation.CONFIRMEE, bookings.create(on(0, 0, 4), student).statut());
        assertEquals(StatutReservation.CONFIRMEE, bookings.create(on(1, 0, 4), student).statut());
        var extra = bookings.create(on(2, 0, 1), student);
        assertEquals(StatutReservation.EN_ATTENTE, extra.statut());
        assertTrue(extra.motif().contains("8 h"));
        assertTrue(mailed(extra.id(), ReservationEvent.DEMANDE));

        mvc.perform(get("/api/admin/reservations").param("statut", "EN_ATTENTE").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + extra.id() + ")].titulaire").value(student));
        mvc.perform(post("/api/admin/reservations/" + extra.id() + "/approuver").with(user(student).roles("STUDENT")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/reservations/" + extra.id() + "/approuver").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("CONFIRMEE"));
        assertTrue(mailed(extra.id(), ReservationEvent.APPROBATION));
        mvc.perform(post("/api/admin/reservations/" + extra.id() + "/approuver").with(user("admin").roles("ADMIN")))
                .andExpect(status().isConflict());
    }

    @Test
    void tooManyUpcomingBookingsWaitAndCanBeRefusedWithAReason() throws Exception {
        for (int day = 0; day < 3; day++) bookings.create(on(day, 0, 1), student);
        var fourth = bookings.create(on(3, 0, 1), student);
        assertEquals(StatutReservation.EN_ATTENTE, fourth.statut());
        String path = "/api/admin/reservations/" + fourth.id() + "/refuser";
        mvc.perform(post(path).with(user("admin").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motif\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(post(path).with(user("admin").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motif\":\"Salle réservée pour un examen.\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("REFUSEE"));
        var refused = bookings.get(fourth.id(), student);
        assertEquals("Salle réservée pour un examen.", refused.motif());
        assertTrue(mailed(fourth.id(), ReservationEvent.REFUS));
        assertEquals(List.of(StatutReservation.EN_ATTENTE, StatutReservation.REFUSEE),
                bookings.history(fourth.id(), student).stream().map(h -> h.statut()).toList());
        // Le créneau refusé redevient libre.
        assertEquals(StatutReservation.CONFIRMEE, bookings.create(on(3, 0, 1), teacher).statut());
    }

    @Test
    void teachersHaveNoQuotaButRespectTheirHorizon() {
        for (int day = 0; day < 5; day++) {
            assertEquals(StatutReservation.CONFIRMEE, bookings.create(on(day, 0, 4), teacher).statut());
        }
        var far = new ReservationRequest(room.getId(), monday.plusDays(70), monday.plusDays(70).plusHours(1));
        assertThrows(RequeteInvalideException.class, () -> bookings.create(far, teacher));
        var studentFar = new ReservationRequest(room.getId(), monday.plusDays(20), monday.plusDays(20).plusHours(1));
        assertThrows(RequeteInvalideException.class, () -> bookings.create(studentFar, student));
    }

    @Test
    void sensitiveRoomsAlwaysWaitAndAreNeverTakenOverAutomatically() {
        room.setValidationRequise(true);
        rooms.saveAndFlush(room);
        var studentRequest = bookings.create(on(0, 0, 2), student);
        assertEquals(StatutReservation.EN_ATTENTE, studentRequest.statut());
        assertThrows(ConflitException.class, () -> bookings.create(on(0, 0, 2), teacher));
        assertEquals(StatutReservation.EN_ATTENTE, bookings.get(studentRequest.id(), student).statut());
        assertEquals(StatutReservation.EN_ATTENTE, bookings.create(on(1, 0, 2), teacher).statut());
    }

    @Test
    void replacedStudentIsOfferedFreeRoomsOfTheSameSize() {
        var bigger = new Room("Salle libre " + UUID.randomUUID(), 40, Set.of());
        bigger.setBatiment(room.getBatiment());
        rooms.saveAndFlush(bigger);
        var displaced = bookings.create(on(0, 0, 2), student);
        bookings.create(on(0, 0, 2), teacher);
        var notice = notifications.findAll().stream()
                .filter(m -> m.getReservation().getId() == displaced.id() && m.getEvenement() == ReservationEvent.PRIORITE)
                .findFirst().orElseThrow();
        assertTrue(notice.getCorps().contains(bigger.getNom()));
        assertEquals("Réservation prioritaire d’un enseignant.", bookings.get(displaced.id(), student).motif());
    }

    @Test
    void checkInKeepsTheRoomAndNoShowsAreReleased() throws Exception {
        var kept = bookings.create(on(0, 0, 1), student);
        var forgotten = bookings.create(on(1, 0, 1), student);
        mvc.perform(post("/api/reservations/" + kept.id() + "/presence").with(user(student).roles("STUDENT")))
                .andExpect(status().isConflict());

        var now = LocalDateTime.now(CAMPUS).withSecond(0).withNano(0);
        moveTo(kept.id(), now.plusMinutes(5), now.plusMinutes(65));
        mvc.perform(post("/api/reservations/" + kept.id() + "/presence").with(user(student).roles("STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.presenceConfirmee").value(true));
        mvc.perform(post("/api/reservations/" + kept.id() + "/presence").with(user(teacher).roles("TEACHER")))
                .andExpect(status().isNotFound());

        moveTo(forgotten.id(), now.minusMinutes(20), now.plusMinutes(40));
        moveTo(kept.id(), now.minusMinutes(20), now.plusMinutes(40));
        assertTrue(bookings.dueNoShows().contains(forgotten.id()));
        assertFalse(bookings.dueNoShows().contains(kept.id()));
        bookings.releaseIfAbsent(forgotten.id());
        bookings.releaseIfAbsent(kept.id());
        assertEquals(StatutReservation.LIBEREE, bookings.get(forgotten.id(), student).statut());
        assertEquals(StatutReservation.CONFIRMEE, bookings.get(kept.id(), student).statut());
        assertTrue(mailed(forgotten.id(), ReservationEvent.LIBERATION));
    }

    @Test
    void quotaShowsTheCurrentWeekAndTheLimitsForEachProfile() throws Exception {
        var booking = bookings.create(on(0, 0, 2), student);
        var now = LocalDateTime.now(CAMPUS).withSecond(0).withNano(0);
        // Une réservation placée maintenant tombe forcément dans la semaine en cours.
        moveTo(booking.id(), now, now.plusMinutes(90));
        bookings.create(on(1, 0, 1), student);
        mvc.perform(get("/api/reservations/quota").with(user(student).roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profil").value("STUDENT"))
                .andExpect(jsonPath("$.minutesCetteSemaine").value(90))
                .andExpect(jsonPath("$.heuresMaxParSemaine").value(8))
                .andExpect(jsonPath("$.reservationsAVenir").value(2))
                .andExpect(jsonPath("$.reservationsAVenirMax").value(3))
                .andExpect(jsonPath("$.horizonJours").value(14));
        mvc.perform(get("/api/reservations/quota").with(user(teacher).roles("TEACHER")))
                .andExpect(jsonPath("$.profil").value("TEACHER"))
                .andExpect(jsonPath("$.heuresMaxParSemaine").doesNotExist())
                .andExpect(jsonPath("$.horizonJours").value(60));
        mvc.perform(get("/api/reservations/quota").with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
    }

    @Test
    void unansweredRequestsExpireAndAdminsCanCancelWithAReason() throws Exception {
        room.setValidationRequise(true);
        rooms.saveAndFlush(room);
        var request = bookings.create(on(0, 0, 1), student);
        var now = LocalDateTime.now(CAMPUS).withSecond(0).withNano(0);
        moveTo(request.id(), now.minusMinutes(1), now.plusMinutes(59));
        assertTrue(bookings.dueExpiredRequests().contains(request.id()));
        bookings.expireIfUnanswered(request.id());
        assertEquals(StatutReservation.REFUSEE, bookings.get(request.id(), student).statut());

        room.setValidationRequise(false);
        rooms.saveAndFlush(room);
        var confirmed = bookings.create(on(1, 0, 1), teacher);
        mvc.perform(post("/api/admin/reservations/" + confirmed.id() + "/annuler").with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"Coupure d’électricité.\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ANNULEE"));
        assertTrue(mailed(confirmed.id(), ReservationEvent.ANNULATION_ADMIN));
        assertThrows(ConflitException.class, () -> bookings.update(confirmed.id(), on(1, 1, 2), teacher));
    }
}
