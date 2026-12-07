package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import ma.ensa.smartcampus.dto.ReservationRequest;
import ma.ensa.smartcampus.dto.RoomBlockRequest;
import ma.ensa.smartcampus.dto.SeriesOccurrence.Etat;
import ma.ensa.smartcampus.dto.SeriesRequest;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.exception.RessourceIntrouvableException;
import ma.ensa.smartcampus.model.ReservationEvent;
import ma.ensa.smartcampus.model.ReservationMail;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.StatutReservation;
import ma.ensa.smartcampus.repository.*;
import ma.ensa.smartcampus.service.AccountCreationService;
import ma.ensa.smartcampus.service.ReservationService;
import ma.ensa.smartcampus.service.RoomBlockService;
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

/** SC-34 : séries hebdomadaires contrôlées date par date avec les règles des réservations simples. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:reservation-series;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ReservationSeriesIntegrationTest {
    static final ZoneId CAMPUS = ZoneId.of("Africa/Casablanca");
    static final LocalTime EIGHT = LocalTime.of(8, 0);
    static final LocalTime TEN = LocalTime.of(10, 0);
    @Autowired ReservationService bookings;
    @Autowired RoomBlockService blocks;
    @Autowired AccountCreationService accounts;
    @Autowired UserRepository users;
    @Autowired RoomRepository rooms;
    @Autowired ReservationRepository rows;
    @Autowired ReservationSerieRepository series;
    @Autowired ReservationMailRepository notifications;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean JavaMailSender smtp;
    Room room;
    String student;
    String teacher;
    String colleague;
    /** Un lundi entre 2 et 8 jours devant nous. */
    final LocalDate monday = LocalDate.now(CAMPUS).plusDays(2).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

    @BeforeEach
    void setup() {
        var suffix = UUID.randomUUID().toString();
        student = "student-" + suffix + "@usms.ac.ma";
        teacher = "teacher-" + suffix + "@usms.ac.ma";
        colleague = "colleague-" + suffix + "@usms.ac.ma";
        activate(accounts.student(student, "test", "Test", "Etudiant", suffix, "Sciences"));
        activate(accounts.teacher(teacher, "test", "Test", "Enseignant", suffix, "Sciences"));
        activate(accounts.teacher(colleague, "test", "Test", "Collegue", "c-" + suffix, "Sciences"));
        room = new Room("S" + suffix.substring(0, 8), 30, Set.of());
        room.setBatiment(suffix);
        rooms.saveAndFlush(room);
    }

    private void activate(Utilisateur user) {
        user.setStatus(AccountStatus.ACTIF);
        user.setEmailVerifiedAt(Instant.now());
        users.saveAndFlush(user);
    }

    private SeriesRequest weeks(int count) {
        return new SeriesRequest(room.getId(), monday, monday.plusWeeks(count - 1), EIGHT, TEN, 1);
    }

    private ReservationRequest single(LocalDate day) {
        return new ReservationRequest(room.getId(), day.atTime(EIGHT), day.atTime(TEN));
    }

    private List<ReservationMail> mails(ReservationEvent event) {
        return notifications.findAll().stream().filter(m -> m.getEvenement() == event).toList();
    }

    /** Semaine 1 : un étudiant ; semaine 2 : libre ; semaine 3 : un autre enseignant ; semaine 4 : salle bloquée. */
    private void busyMonth() {
        bookings.create(single(monday), student);
        bookings.create(single(monday.plusWeeks(2)), colleague);
        blocks.create(room.getId(), new RoomBlockRequest(monday.plusWeeks(3).atTime(EIGHT),
                monday.plusWeeks(3).atTime(TEN), "Peinture"), "admin");
    }

    @Test
    void previewAppliesTheSingleBookingRulesToEachDateWithoutSavingAnything() {
        busyMonth();
        long before = rows.count();
        var preview = bookings.previewSeries(weeks(4), teacher);
        assertEquals(List.of(Etat.PRIORITAIRE, Etat.LIBRE, Etat.INDISPONIBLE, Etat.INDISPONIBLE),
                preview.stream().map(o -> o.etat()).toList());
        assertEquals("Remplacera 1 réservation étudiante.", preview.get(0).motif());
        assertEquals("Cette salle est déjà réservée sur ce créneau.", preview.get(2).motif());
        assertEquals("Cette salle est bloquée sur ce créneau.", preview.get(3).motif());
        assertEquals(monday.plusWeeks(1).atTime(EIGHT), preview.get(1).debut());
        assertEquals(before, rows.count());
    }

    @Test
    void bookingASeriesKeepsFreeDatesSkipsTheOthersAndSendsOneSummary() {
        busyMonth();
        var studentBooking = bookings.timetable(student).get(0);
        var result = bookings.createSeries(weeks(4), teacher);
        assertEquals(2, result.reservees().size());
        assertEquals(2, result.ignorees().size());
        assertTrue(result.reservees().stream().allMatch(r -> r.statut() == StatutReservation.CONFIRMEE
                && Long.valueOf(result.serieId()).equals(r.serieId())));
        assertEquals(StatutReservation.REMPLACEE, bookings.get(studentBooking.id(), student).statut());

        var summaries = mails(ReservationEvent.SERIE).stream()
                .filter(m -> m.getDestinataire().equals(teacher)).toList();
        assertEquals(1, summaries.size());
        assertTrue(summaries.get(0).getCorps().contains("Dates non réservées"));
        assertTrue(summaries.get(0).getCorps().contains("Peinture") || summaries.get(0).getCorps().contains("bloquée"));
        var ids = result.reservees().stream().map(r -> r.id()).toList();
        assertTrue(mails(ReservationEvent.CONFIRMATION).stream().noneMatch(m -> ids.contains(m.getReservation().getId())));
        assertTrue(mails(ReservationEvent.PRIORITE).stream()
                .anyMatch(m -> m.getReservation().getId() == studentBooking.id()));
    }

    @Test
    void datesBeyondTheTeacherHorizonAreSkipped() {
        var result = bookings.createSeries(weeks(12), teacher);
        var limit = LocalDate.now(CAMPUS).plusDays(60);
        assertFalse(result.ignorees().isEmpty());
        assertTrue(result.ignorees().stream().allMatch(o -> o.motif().contains("60 jours")
                && o.debut().toLocalDate().isAfter(limit)));
        assertTrue(result.reservees().stream().noneMatch(r -> r.debut().toLocalDate().isAfter(limit)));
        assertEquals(12, result.reservees().size() + result.ignorees().size());
    }

    @Test
    void everyOtherWeekAndApprovalRoomsFollowTheUsualRules() {
        room.setValidationRequise(true);
        rooms.saveAndFlush(room);
        var request = new SeriesRequest(room.getId(), monday, monday.plusWeeks(4), EIGHT, TEN, 2);
        var preview = bookings.previewSeries(request, teacher);
        assertEquals(3, preview.size());
        assertTrue(preview.stream().allMatch(o -> o.etat() == Etat.VALIDATION));
        var result = bookings.createSeries(request, teacher);
        assertTrue(result.reservees().stream().allMatch(r -> r.statut() == StatutReservation.EN_ATTENTE));
        assertEquals(List.of(monday, monday.plusWeeks(2), monday.plusWeeks(4)),
                result.reservees().stream().map(r -> r.debut().toLocalDate()).toList());
    }

    @Test
    void nothingIsSavedWhenNoDateIsAvailable() {
        bookings.create(single(monday), colleague);
        bookings.create(single(monday.plusWeeks(1)), colleague);
        long before = series.count();
        assertThrows(ConflitException.class, () -> bookings.createSeries(weeks(2), teacher));
        assertEquals(before, series.count());
    }

    @Test
    void cancellingASeriesCancelsItsUpcomingDatesOnlyForItsOwner() {
        var result = bookings.createSeries(weeks(3), teacher);
        var middle = result.reservees().get(1);
        // Chaque date reste une réservation ordinaire : on peut l'annuler seule.
        bookings.cancel(middle.id(), teacher);
        assertThrows(RessourceIntrouvableException.class, () -> bookings.cancelSeries(result.serieId(), colleague));
        assertEquals(2, bookings.cancelSeries(result.serieId(), teacher));
        assertTrue(bookings.timetable(teacher).stream().noneMatch(r -> r.statut().actif()));
        assertEquals(1, mails(ReservationEvent.SERIE_ANNULATION).stream()
                .filter(m -> m.getDestinataire().equals(teacher)).count());
        assertEquals(0, bookings.cancelSeries(result.serieId(), teacher));
        // Le créneau est de nouveau libre pour un autre enseignant.
        assertEquals(StatutReservation.CONFIRMEE, bookings.create(single(monday), colleague).statut());
    }

    @Test
    void onlyTeachersCanBookASeriesAndRequestsAreValidated() throws Exception {
        var body = json.writeValueAsBytes(weeks(2));
        for (var path : List.of("/api/reservations/series/apercu", "/api/reservations/series")) {
            mvc.perform(post(path).with(user(student).roles("STUDENT")).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/reservations/series").with(user(teacher).roles("TEACHER"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.reservees.length()").value(2));
        for (var invalid : List.of(
                new SeriesRequest(room.getId(), monday, monday.plusWeeks(1), LocalTime.of(11, 0), LocalTime.of(13, 0), 1),
                new SeriesRequest(room.getId(), monday, monday.minusDays(1), EIGHT, TEN, 1),
                new SeriesRequest(room.getId(), monday, monday.plusWeeks(27), EIGHT, TEN, 1),
                new SeriesRequest(room.getId(), monday, monday.plusWeeks(2), EIGHT, TEN, 5))) {
            mvc.perform(post("/api/reservations/series/apercu").with(user(teacher).roles("TEACHER"))
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(invalid)))
                    .andExpect(status().isBadRequest());
        }
    }
}
