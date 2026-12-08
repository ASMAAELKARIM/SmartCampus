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
import java.util.Set;
import java.util.UUID;
import ma.ensa.smartcampus.dto.IncidentAssignment;
import ma.ensa.smartcampus.dto.IncidentRequest;
import ma.ensa.smartcampus.dto.ReservationRequest;
import ma.ensa.smartcampus.dto.RoomFilter;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.model.*;
import ma.ensa.smartcampus.repository.*;
import ma.ensa.smartcampus.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** SC-43 : blocage d'une salle après un incident, réservations impactées et réouverture validée. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:room-unavailability;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RoomUnavailabilityIntegrationTest {
    static final ZoneId CAMPUS = ZoneId.of("Africa/Casablanca");
    @Autowired MockMvc mvc;
    @Autowired IncidentService incidents;
    @Autowired ReservationService bookings;
    @Autowired RoomService roomService;
    @Autowired RoomBlockService roomBlocks;
    @Autowired AccountCreationService accounts;
    @Autowired UserRepository users;
    @Autowired RoomRepository rooms;
    @Autowired ReservationMailRepository bookingMails;
    @MockBean JavaMailSender smtp;
    Room room;
    Room spare;
    String student;
    String teacher;
    String admin;
    String tech;
    long techId;
    final LocalDateTime monday = LocalDate.now(CAMPUS).plusDays(2)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).atTime(8, 0);

    @BeforeEach
    void setup() {
        var suffix = UUID.randomUUID().toString();
        student = "student-" + suffix + "@usms.ac.ma";
        teacher = "teacher-" + suffix + "@usms.ac.ma";
        admin = "admin-" + suffix + "@usms.ac.ma";
        tech = "tech-" + suffix + "@usms.ac.ma";
        activate(accounts.student(student, "test", "Test", "Etudiant", suffix, "Sciences"));
        activate(accounts.teacher(teacher, "test", "Test", "Enseignant", suffix, "Sciences"));
        activate(accounts.administrator(admin, "test", "Test", "Admin"));
        techId = activate(accounts.technician(tech, "test", "Karim", "Technicien")).getId();
        room = new Room("U" + suffix.substring(0, 8), 30, Set.of(TypeEquipement.PROJECTEUR));
        room.setBatiment(suffix);
        rooms.saveAndFlush(room);
        spare = new Room("Libre " + suffix.substring(0, 8), 40, Set.of());
        spare.setBatiment(suffix);
        rooms.saveAndFlush(spare);
    }

    private Utilisateur activate(Utilisateur user) {
        user.setStatus(AccountStatus.ACTIF);
        user.setEmailVerifiedAt(Instant.now());
        user.setMfaActivatedAt(Instant.now());
        return users.saveAndFlush(user);
    }

    private ReservationRequest slot(int day) {
        return new ReservationRequest(room.getId(), monday.plusDays(day), monday.plusDays(day).plusHours(2));
    }

    private long criticalIncident() {
        return incidents.report(new IncidentRequest(room.getId(), TypeIncident.INFRASTRUCTURE, null,
                PrioriteIncident.CRITIQUE, "Fuite d'eau importante au plafond."), student).incident().id();
    }

    @Test
    void blockingCancelsEachAffectedBookingExplicitlyAndStopsNewOnes() throws Exception {
        var studentBooking = bookings.create(slot(0), student);
        var teacherBooking = bookings.create(slot(1), teacher);
        long id = criticalIncident();

        var preview = incidents.blockPreview(id);
        assertEquals(2, preview.size());
        assertTrue(preview.stream().anyMatch(r -> r.id() == studentBooking.id() && r.titulaire().equals(student)));

        var blocked = incidents.blockRoom(id, admin);
        assertTrue(blocked.salleBloquee());
        for (var booking : java.util.List.of(bookings.get(studentBooking.id(), student), bookings.get(teacherBooking.id(), teacher))) {
            assertEquals(StatutReservation.ANNULEE, booking.statut());
            assertTrue(booking.motif().contains(blocked.reference()));
        }
        var notice = bookingMails.findAll().stream()
                .filter(m -> m.getReservation().getId() == studentBooking.id() && m.getEvenement() == ReservationEvent.INDISPONIBILITE)
                .findFirst().orElseThrow();
        assertTrue(notice.getCorps().contains(spare.getNom()), "des salles équivalentes sont proposées");
        assertTrue(incidents.adminHistory(id).stream().anyMatch(h -> h.note() != null && h.note().contains("2 réservations annulées")));

        // Plus aucune réservation possible, et la salle disparaît des recherches sur ses créneaux.
        var error = assertThrows(ConflitException.class, () -> bookings.create(slot(2), teacher));
        assertEquals("Cette salle est bloquée sur ce créneau.", error.getMessage());
        var search = roomService.search(new RoomFilter(null, null, room.getBatiment(), null,
                monday.plusDays(3), monday.plusDays(3).plusHours(1)), false);
        assertTrue(search.stream().noneMatch(r -> r.id().equals(room.getId())));
        assertTrue(search.stream().anyMatch(r -> r.id().equals(spare.getId())));
        assertEquals(1, roomBlocks.upcoming(room.getId()).size());
        assertNull(roomBlocks.upcoming(room.getId()).get(0).fin(), "blocage jusqu'à réparation");
        assertThrows(ConflitException.class, () -> incidents.blockRoom(id, admin));
    }

    @Test
    void theRoomStaysBlockedAfterTheRepairUntilAnAdminReopensIt() throws Exception {
        long id = criticalIncident();
        incidents.blockRoom(id, admin);
        incidents.assign(id, new IncidentAssignment(techId, PrioriteIncident.CRITIQUE), admin);
        incidents.start(id, tech);
        var resolved = incidents.resolve(id, "Plafond réparé et séché.", tech);
        assertEquals(StatutIncident.RESOLU, resolved.statut());
        assertTrue(resolved.salleBloquee(), "la réouverture doit être validée par un administrateur");
        assertThrows(ConflitException.class, () -> bookings.create(slot(0), teacher));

        mvc.perform(post("/api/admin/incidents/" + id + "/reouverture").with(user(student).roles("STUDENT")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/incidents/" + id + "/reouverture").with(user(admin).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.salleBloquee").value(false));
        assertEquals(StatutReservation.CONFIRMEE, bookings.create(slot(0), teacher).statut());
        assertThrows(ConflitException.class, () -> incidents.reopenRoom(id, admin));
        assertTrue(incidents.adminHistory(id).stream().anyMatch(h -> "Salle rouverte.".equals(h.note())));
    }

    @Test
    void onlyAdminsBlockAndOnlyOpenIncidentsCanBeBlocked() throws Exception {
        long id = criticalIncident();
        mvc.perform(get("/api/admin/incidents/" + id + "/blocage").with(user(admin).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/admin/incidents/" + id + "/blocage").with(user(tech).roles("TECHNICIAN")))
                .andExpect(status().isForbidden());
        incidents.reject(id, "Simple trace d'humidité, pas de fuite.", admin);
        assertThrows(ConflitException.class, () -> incidents.blockRoom(id, admin));
        mvc.perform(get("/api/admin/incidents/" + id + "/blocage").with(user(admin).roles("ADMIN")))
                .andExpect(status().isConflict());
    }
}
