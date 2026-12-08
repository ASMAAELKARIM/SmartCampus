package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ma.ensa.smartcampus.dto.IncidentAssignment;
import ma.ensa.smartcampus.dto.IncidentRequest;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.model.IncidentEvent;
import ma.ensa.smartcampus.model.PrioriteIncident;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.StatutIncident;
import ma.ensa.smartcampus.model.TypeEquipement;
import ma.ensa.smartcampus.model.TypeIncident;
import ma.ensa.smartcampus.repository.*;
import ma.ensa.smartcampus.service.AccountCreationService;
import ma.ensa.smartcampus.service.IncidentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** SC-50 (rôle technicien), SC-42 (administration) et SC-51 (interventions du technicien). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:maintenance;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class MaintenanceWorkflowIntegrationTest {
    static final String TECH_PASSWORD = "Tech-Pass-2026";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired IncidentService service;
    @Autowired AccountCreationService accounts;
    @Autowired UserRepository users;
    @Autowired RoomRepository rooms;
    @Autowired IncidentMailRepository notifications;
    @MockBean JavaMailSender smtp;
    Room room;
    String student;
    String admin;
    String tech;
    String otherTech;
    long techId;

    @BeforeEach
    void setup() {
        var suffix = UUID.randomUUID().toString();
        student = "student-" + suffix + "@usms.ac.ma";
        admin = "admin-" + suffix + "@usms.ac.ma";
        tech = "tech-" + suffix + "@usms.ac.ma";
        otherTech = "tech2-" + suffix + "@usms.ac.ma";
        activate(accounts.student(student, "test", "Test", "Etudiant", suffix, "Sciences"));
        activate(accounts.administrator(admin, "test", "Test", "Admin"));
        techId = activate(accounts.technician(tech, TECH_PASSWORD, "Karim", "Technicien")).getId();
        activate(accounts.technician(otherTech, "test", "Autre", "Technicien"));
        room = new Room("M" + suffix.substring(0, 8), 30, Set.of(TypeEquipement.PROJECTEUR));
        room.setBatiment(suffix);
        rooms.saveAndFlush(room);
    }

    private Utilisateur activate(Utilisateur user) {
        user.setStatus(AccountStatus.ACTIF);
        user.setEmailVerifiedAt(Instant.now());
        user.setMfaActivatedAt(Instant.now());
        return users.saveAndFlush(user);
    }

    private long reportProjector(PrioriteIncident priority) {
        return service.report(new IncidentRequest(room.getId(), TypeIncident.EQUIPEMENT, TypeEquipement.PROJECTEUR,
                priority, "Le vidéoprojecteur ne s'allume plus."), student).incident().id();
    }

    private boolean mailed(long id, IncidentEvent event, String to) {
        return notifications.findAll().stream().anyMatch(m -> m.getIncident().getId() == id
                && m.getEvenement() == event && m.getDestinataire().equals(to));
    }

    @Test
    void adminsCreateTechniciansThroughTheStaffEnrollment() throws Exception {
        var body = json.writeValueAsBytes(Map.of("email", "nouveau-" + UUID.randomUUID() + "@usms.ac.ma",
                "password", "Initial-Pass-1", "firstName", "Nadia", "lastName", "Technicienne"));
        mvc.perform(post("/api/admin/techniciens").with(user(student).roles("STUDENT"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/techniciens").with(user(admin).roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("TECHNICIAN"))
                .andExpect(jsonPath("$.status").value("EN_ATTENTE"));
        mvc.perform(post("/api/admin/techniciens").with(user(admin).roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/techniciens").with(user(admin).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email == '" + tech + "')].role").value("TECHNICIAN"));
    }

    @Test
    void techniciansLogInAndOnlyReachTheirOwnPages() throws Exception {
        mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("email", tech, "password", TECH_PASSWORD))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("TECHNICIAN"));
        mvc.perform(get("/api/technicien/interventions").with(user(tech).roles("TECHNICIAN"))).andExpect(status().isOk());
        mvc.perform(get("/api/salles").with(user(tech).roles("TECHNICIAN"))).andExpect(status().isOk());
        mvc.perform(get("/api/reservations").with(user(tech).roles("TECHNICIAN"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/incidents").with(user(tech).roles("TECHNICIAN"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/technicien/interventions").with(user(student).roles("STUDENT"))).andExpect(status().isForbidden());
    }

    @Test
    void assignedTechnicianTakesTheIncidentFromReportToResolution() throws Exception {
        long id = reportProjector(PrioriteIncident.MOYEN);
        long studentId = users.findByEmailAndStatus(student, AccountStatus.ACTIF).orElseThrow().getId();
        assertThrows(Exception.class, () -> service.assign(id, new IncidentAssignment(studentId, PrioriteIncident.ELEVE), admin));
        mvc.perform(put("/api/admin/incidents/" + id + "/assignation").with(user(student).roles("STUDENT"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(new IncidentAssignment(techId, PrioriteIncident.ELEVE))))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/incidents/" + id + "/assignation").with(user(admin).roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(new IncidentAssignment(techId, PrioriteIncident.ELEVE))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priorite").value("ELEVE"))
                .andExpect(jsonPath("$.technicien").value(tech))
                .andExpect(jsonPath("$.statut").value("SIGNALE"));
        assertTrue(mailed(id, IncidentEvent.ASSIGNATION, tech));

        assertEquals(List.of(id), service.assignedTo(tech).stream().map(i -> i.id()).toList());
        assertTrue(service.assignedTo(otherTech).isEmpty());
        assertThrows(AccessDeniedException.class, () -> service.start(id, otherTech));
        assertThrows(ConflitException.class, () -> service.resolve(id, "Lampe remplacée.", tech));

        mvc.perform(post("/api/technicien/interventions/" + id + "/prise-en-charge").with(user(tech).roles("TECHNICIAN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("EN_COURS"));
        assertTrue(mailed(id, IncidentEvent.PRISE_EN_CHARGE, student));
        mvc.perform(post("/api/technicien/interventions/" + id + "/resolution").with(user(tech).roles("TECHNICIAN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/technicien/interventions/" + id + "/resolution").with(user(tech).roles("TECHNICIAN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Lampe du projecteur remplacée.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("RESOLU"))
                .andExpect(jsonPath("$.motif").value("Lampe du projecteur remplacée."));
        assertTrue(mailed(id, IncidentEvent.RESOLUTION, student));

        var history = service.technicianHistory(id, tech);
        assertEquals(List.of(StatutIncident.SIGNALE, StatutIncident.SIGNALE, StatutIncident.EN_COURS, StatutIncident.RESOLU),
                history.stream().map(h -> h.statut()).toList());
        assertEquals(admin, history.get(1).auteur());
        assertEquals(tech, history.get(3).auteur());
        assertThrows(ConflitException.class, () -> service.reject(id, "Doublon.", admin));
    }

    @Test
    void adminsRejectWithAReasonAndSeeTheMostUrgentFirst() throws Exception {
        long medium = reportProjector(PrioriteIncident.MOYEN);
        long critical = service.report(new IncidentRequest(room.getId(), TypeIncident.INFRASTRUCTURE, null,
                PrioriteIncident.CRITIQUE, "Fuite d'eau importante au plafond."), student).incident().id();
        var open = service.adminList(null).stream().map(i -> i.id()).filter(i -> i == medium || i == critical).toList();
        assertEquals(List.of(critical, medium), open);

        mvc.perform(post("/api/admin/incidents/" + medium + "/rejet").with(user(admin).roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/incidents/" + medium + "/rejet").with(user(admin).roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Déjà signalé sous une autre référence.\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("REJETE"));
        assertTrue(mailed(medium, IncidentEvent.REJET, student));
        assertEquals(StatutIncident.REJETE, service.mine(student).stream().filter(i -> i.id() == medium)
                .findFirst().orElseThrow().statut());
        mvc.perform(get("/api/admin/incidents").param("statut", "REJETE").with(user(admin).roles("ADMIN")))
                .andExpect(jsonPath("$[?(@.id == " + medium + ")].motif").value("Déjà signalé sous une autre référence."));
        // Un administrateur ne fait pas avancer un incident sans technicien assigné.
        assertThrows(ConflitException.class, () -> service.start(critical, admin));
    }
}
