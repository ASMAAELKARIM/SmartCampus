package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.concurrent.*;
import ma.ensa.smartcampus.dto.*;
import ma.ensa.smartcampus.entity.*;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.model.*;
import ma.ensa.smartcampus.repository.*;
import ma.ensa.smartcampus.service.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:reservations;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ReservationIntegrationTest {
    @Autowired ReservationService bookings;
    @Autowired RoomBlockService blocks;
    @Autowired AccountCreationService accounts;
    @Autowired UserRepository users;
    @Autowired RoomRepository rooms;
    @Autowired ReservationMailRepository notifications;
    @Autowired ReservationMailService sender;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ReservationRepository reservationRows;
    @MockBean JavaMailSender smtp;
    static final ZoneId CAMPUS = ZoneId.of("Africa/Casablanca");
    Room room;
    String student;
    String teacher;
    // Un lundi entre 2 et 8 jours devant nous : dans l’horizon de réservation, plus de 24 h à l’avance,
    // et les jours suivants restent dans la même semaine.
    final LocalDateTime start = LocalDate.now(CAMPUS).plusDays(2)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).atTime(8, 0);

    @BeforeEach
    void setup() {
        var suffix = UUID.randomUUID().toString();
        student = "student-" + suffix + "@usms.ac.ma";
        teacher = "teacher-" + suffix + "@usms.ac.ma";
        activate(accounts.student(student, "test", "Test", "Etudiant", suffix, "Sciences"));
        activate(accounts.teacher(teacher, "test", "Test", "Enseignant", suffix, "Sciences"));
        room = new Room("A101", 30, Set.of());
        room.setBatiment(suffix);
        rooms.saveAndFlush(room);
    }

    private void activate(Utilisateur user) {
        user.setStatus(AccountStatus.ACTIF);
        user.setEmailVerifiedAt(Instant.now());
        users.saveAndFlush(user);
    }
    private ReservationRequest slot(int from, int to) {
        return new ReservationRequest(room.getId(), start.plusHours(from), start.plusHours(to));
    }
    private List<ReservationMail> mailFor(long id) {
        return notifications.findAll().stream().filter(m -> m.getReservation().getId() == id).toList();
    }
    private List<ReservationDetails> active(String email) {
        return bookings.timetable(email).stream().filter(r -> r.statut().actif()).toList();
    }
    private boolean due(long id) {
        return notifications.pending(Instant.now(), PageRequest.of(0, 1000)).contains(id);
    }

    @Test
    void priorityUpdatesTimetablesAndDeliversConfirmationsThenCancellation() throws Exception {
        var request = slot(0, 2);
        var created = mvc.perform(post("/api/reservations").with(user(student).roles("STUDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var first = json.readValue(created.getContentAsByteArray(), ReservationDetails.class);
        mvc.perform(get(created.getHeader("Location")).with(user(student).roles("STUDENT"))).andExpect(status().isOk());
        mvc.perform(get(created.getHeader("Location")).with(user(teacher).roles("TEACHER"))).andExpect(status().isNotFound());
        var query = get("/api/salles").param("batiment", room.getBatiment())
                .param("debut", request.debut().toString()).param("fin", request.fin().toString());
        mvc.perform(query.with(user(student).roles("STUDENT"))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(query.with(user(teacher).roles("TEACHER"))).andExpect(jsonPath("$[0].prioriteEnseignantRequise").value(true));
        var second = bookings.create(slot(1, 2), teacher);
        assertEquals(StatutReservation.REMPLACEE, bookings.get(first.id(), student).statut());
        assertTrue(active(student).isEmpty());
        assertEquals(List.of(second), bookings.timetable(teacher));
        mvc.perform(query.with(user(teacher).roles("TEACHER"))).andExpect(jsonPath("$.length()").value(0));
        var confirmations = mailFor(first.id());
        assertEquals(2, confirmations.size());
        var initial = confirmations.stream().filter(m -> m.getEvenement() == ReservationEvent.CONFIRMATION).findFirst().orElseThrow();
        var cancelled = confirmations.stream().filter(m -> m.getEvenement() == ReservationEvent.PRIORITE).findFirst().orElseThrow();
        assertFalse(due(cancelled.getId()));
        sender.deliver(initial.getId());
        assertTrue(due(cancelled.getId()));
        sender.deliver(cancelled.getId());
        sender.deliver(mailFor(second.id()).get(0).getId());
        var emails = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp, times(3)).send(emails.capture());
        var sent = emails.getAllValues();
        assertArrayEquals(new String[]{student}, sent.get(0).getTo());
        assertTrue(sent.get(0).getText().contains(room.getBatiment()));
        assertArrayEquals(new String[]{student}, sent.get(1).getTo());
        assertTrue(sent.get(1).getText().contains("/salles"));
        assertTrue(sent.get(1).getText().contains(start.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " de 08:00 à 10:00"));
        assertArrayEquals(new String[]{teacher}, sent.get(2).getTo());
    }

    @Test
    void planningCommunParSalleEtParJour() throws Exception {
        String path = "/api/salles/" + room.getId() + "/emploi-du-temps";
        String day = start.toLocalDate().toString();
        mvc.perform(get(path).param("date", day)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/salles/99999999/emploi-du-temps").param("date", day).with(user(student)))
                .andExpect(status().isNotFound());

        var other = rooms.saveAndFlush(new Room("Autre salle " + UUID.randomUUID(), 25, Set.of()));
        bookings.create(new ReservationRequest(other.getId(), start.plusHours(3), start.plusHours(4)), teacher);
        bookings.create(new ReservationRequest(room.getId(), start.plusDays(1), start.plusDays(1).plusHours(4)), teacher);
        bookings.create(slot(0, 2), student);
        var studentView = get(path).param("date", day).with(user(student).roles("STUDENT"));
        mvc.perform(get(path).param("date", day).with(user("autre").roles("TEACHER")))
                .andExpect(jsonPath("$[0].etat").value("RESERVE_ETUDIANT"))
                .andExpect(jsonPath("$[1].etat").value("LIBRE"))
                .andExpect(jsonPath("$.length()").value(3));

        bookings.create(slot(1, 2), teacher);
        var block = blocks.create(room.getId(), new RoomBlockRequest(start.plusHours(3),
                start.plusHours(7), "Entretien interne"), "admin");
        var entries = json.readTree(mvc.perform(studentView).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray());
        assertEquals(6, entries.size());
        var times = List.of("08:00-09:00 LIBRE", "09:00-10:00 RESERVE_ENSEIGNANT", "10:00-11:00 LIBRE",
                "11:00-12:00 BLOQUE", "14:00-15:00 BLOQUE", "15:00-18:00 LIBRE");
        for (int i = 0; i < entries.size(); i++) {
            var slot = entries.get(i);
            assertEquals(3, slot.size());
            assertEquals(times.get(i), slot.get("debut").asText().substring(11, 16) + "-"
                    + slot.get("fin").asText().substring(11, 16) + " " + slot.get("etat").asText());
        }
        blocks.release(room.getId(), block.id(), "admin");
        mvc.perform(studentView).andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[3].etat").value("LIBRE"));
    }

    @Test
    void ownerCanMoveAndCancelWithoutDuplicatingMessages() throws Exception {
        var booking = bookings.create(slot(0, 2), student);
        var other = rooms.saveAndFlush(new Room("Autre " + UUID.randomUUID(), 20, Set.of()));
        var target = new ReservationRequest(other.getId(), start.plusHours(1), start.plusHours(2));
        String path = "/api/reservations/" + booking.id();
        var body = json.writeValueAsBytes(target);
        mvc.perform(put(path).with(user(teacher).roles("TEACHER")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        mvc.perform(delete(path).with(user(teacher).roles("TEACHER"))).andExpect(status().isNotFound());
        bookings.update(booking.id(), slot(0, 1), student);
        var block = blocks.create(other.getId(), new RoomBlockRequest(target.debut(), target.fin(), "Entretien"), "admin");
        mvc.perform(put(path).with(user(student).roles("STUDENT")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        assertEquals(room.getId().longValue(), bookings.get(booking.id(), student).salleId());
        assertEquals(2, mailFor(booking.id()).size());
        blocks.release(other.getId(), block.id(), "admin");
        for (int i = 0; i < 2; i++) {
            mvc.perform(put(path).with(user(student).roles("STUDENT")).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.salleId").value(other.getId()));
        }
        bookings.create(slot(0, 2), teacher);
        for (int i = 0; i < 2; i++) {
            mvc.perform(delete(path).with(user(student).roles("STUDENT"))).andExpect(status().isNoContent());
        }
        assertTrue(active(student).isEmpty());
        bookings.create(target, teacher);
        assertEquals(4, mailFor(booking.id()).size());
        assertTrue(mailFor(booking.id()).stream().anyMatch(m -> m.getEvenement() == ReservationEvent.ANNULATION
                && m.getCorps().contains("à votre demande")));
    }

    @Test
    void teacherEditReplacesStudentOnlyAfterAllConflictsAreChecked() {
        var original = bookings.create(slot(0, 1), teacher);
        var displaced = bookings.create(slot(1, 3), student);
        bookings.create(slot(3, 4), teacher);
        assertThrows(ConflitException.class, () -> bookings.update(original.id(), slot(2, 4), teacher));
        assertEquals(original, bookings.get(original.id(), teacher));
        assertEquals(StatutReservation.CONFIRMEE, bookings.get(displaced.id(), student).statut());
        bookings.update(original.id(), slot(1, 3), teacher);
        assertEquals(StatutReservation.REMPLACEE, bookings.get(displaced.id(), student).statut());
        assertEquals(2, mailFor(displaced.id()).size());
    }

    @Test
    void mixedConflictsRollBackAndMaintenanceCannotOverlap() {
        var first = bookings.create(slot(0, 1), student);
        bookings.create(slot(1, 2), teacher);
        assertThrows(ConflitException.class, () -> bookings.create(slot(0, 2), teacher));
        assertEquals(StatutReservation.CONFIRMEE, bookings.get(first.id(), student).statut());
        assertEquals(1, mailFor(first.id()).size());
        assertThrows(ConflitException.class, () -> blocks.create(room.getId(),
                new RoomBlockRequest(start, start.plusHours(1), "Entretien"), "admin"));
        blocks.create(room.getId(), new RoomBlockRequest(start.plusHours(2), start.plusHours(3), "Entretien"), "admin");
        assertThrows(ConflitException.class, () -> bookings.create(slot(2, 3), teacher));
    }

    @Test
    void refusesInvalidPeriodsAndUnauthorizedProfiles() throws Exception {
        for (var request : List.of(slot(3, 7), slot(0, 0),
                new ReservationRequest(room.getId(), start.minusYears(50), start.minusYears(50).plusHours(1)))) {
            mvc.perform(post("/api/reservations").with(user(student).roles("STUDENT"))
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request))).andExpect(status().isBadRequest());
        }
        var body = json.writeValueAsBytes(slot(0, 1));
        mvc.perform(post("/api/reservations").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/reservations").with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        assertTrue(bookings.timetable(student).isEmpty());
    }

    @Test
    void smtpFailureCanBeRetriedWithoutLosingBooking() {
        var booking = bookings.create(slot(0, 1), student);
        long id = mailFor(booking.id()).get(0).getId();
        doThrow(new MailSendException("SMTP indisponible")).doNothing().when(smtp).send(any(SimpleMailMessage.class));
        sender.deliver(id);
        var pending = notifications.findById(id).orElseThrow();
        assertTrue(pending.getProchainEssai().isAfter(Instant.now()));
        assertEquals(List.of(booking), bookings.timetable(student));
        pending.setProchainEssai(Instant.now().minusSeconds(1));
        notifications.save(pending);
        sender.deliver(id);
        sender.deliver(id);
        verify(smtp, times(2)).send(any(SimpleMailMessage.class));
        assertNull(notifications.findById(id).orElseThrow().getProchainEssai());
    }

    @Test
    void concurrentRequestsForOneRoomLeaveOneActiveTeacherBooking() throws Exception {
        var gate = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var results = new ArrayList<Future<Boolean>>();
            for (var email : List.of(student, teacher)) {
                results.add(pool.submit(() -> {
                    gate.await(10, TimeUnit.SECONDS);
                    try { bookings.create(slot(0, 1), email); return true; }
                    catch (ConflitException conflict) { return false; }
                }));
            }
            results.get(0).get(15, TimeUnit.SECONDS);
            assertTrue(results.get(1).get(15, TimeUnit.SECONDS));
            assertTrue(active(student).isEmpty());
            assertEquals(1, active(teacher).size());
        } finally { pool.shutdownNow(); }
    }
}
