package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ma.ensa.smartcampus.dto.IncidentRequest;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** SC-41 : signalement d'incident, anti-doublon et suivi par le déclarant. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:incidents;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class IncidentIntegrationTest {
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
    String teacher;

    @BeforeEach
    void setup() {
        var suffix = UUID.randomUUID().toString();
        student = "student-" + suffix + "@usms.ac.ma";
        teacher = "teacher-" + suffix + "@usms.ac.ma";
        activate(accounts.student(student, "test", "Test", "Etudiant", suffix, "Sciences"));
        activate(accounts.teacher(teacher, "test", "Test", "Enseignant", suffix, "Sciences"));
        room = new Room("I" + suffix.substring(0, 8), 30, Set.of(TypeEquipement.PROJECTEUR, TypeEquipement.CLIMATISEUR));
        room.setBatiment(suffix);
        rooms.saveAndFlush(room);
    }

    private void activate(Utilisateur user) {
        user.setStatus(AccountStatus.ACTIF);
        user.setEmailVerifiedAt(Instant.now());
        users.saveAndFlush(user);
    }

    private ResultActions report(String email, String role, Object body) throws Exception {
        return mvc.perform(post("/api/incidents").with(user(email).roles(role))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }

    private IncidentRequest projector() {
        return new IncidentRequest(room.getId(), TypeIncident.EQUIPEMENT, TypeEquipement.PROJECTEUR,
                PrioriteIncident.ELEVE, "Le vidéoprojecteur ne s'allume plus.");
    }

    @Test
    void reportGetsAReferenceAHistoryAndAConfirmationEmail() throws Exception {
        report(student, "STUDENT", projector())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.doublon").value(false))
                .andExpect(jsonPath("$.incident.reference").value(org.hamcrest.Matchers.matchesPattern("INC-\\d{4}-\\d{4}")))
                .andExpect(jsonPath("$.incident.statut").value("SIGNALE"))
                .andExpect(jsonPath("$.incident.equipement").value("PROJECTEUR"))
                .andExpect(jsonPath("$.incident.technicien").doesNotExist());
        var mine = service.mine(student);
        assertEquals(1, mine.size());
        assertNotNull(mine.get(0).dateDeclaration());
        assertEquals(StatutIncident.SIGNALE, service.history(mine.get(0).id(), student).get(0).statut());
        assertTrue(notifications.findAll().stream().anyMatch(m -> m.getIncident().getId() == mine.get(0).id()
                && m.getEvenement() == IncidentEvent.SIGNALEMENT && m.getDestinataire().equals(student)));
    }

    @Test
    void theSameOpenProblemIsNotReportedTwice() throws Exception {
        report(student, "STUDENT", projector()).andExpect(status().isCreated());
        long first = service.mine(student).get(0).id();
        report(teacher, "TEACHER", projector())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.doublon").value(true))
                .andExpect(jsonPath("$.incident.id").value(first));
        assertTrue(service.mine(teacher).isEmpty());
        // Un autre équipement de la même salle est un autre problème.
        var airCo = new IncidentRequest(room.getId(), TypeIncident.EQUIPEMENT, TypeEquipement.CLIMATISEUR,
                PrioriteIncident.MOYEN, "La climatisation fait un bruit anormal.");
        report(teacher, "TEACHER", airCo).andExpect(status().isCreated()).andExpect(jsonPath("$.doublon").value(false));
    }

    @Test
    void requiredFieldsAndRoomEquipmentAreChecked() throws Exception {
        mvc.perform(post("/api/incidents").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(projector()))).andExpect(status().isUnauthorized());
        report(student, "STUDENT", Map.of("salleId", room.getId(), "type", "EQUIPEMENT", "priorite", "ELEVE"))
                .andExpect(status().isBadRequest());
        report(student, "STUDENT", new IncidentRequest(room.getId(), TypeIncident.AUTRE, null, PrioriteIncident.FAIBLE, "court"))
                .andExpect(status().isBadRequest());
        report(student, "STUDENT", new IncidentRequest(room.getId(), TypeIncident.EQUIPEMENT, TypeEquipement.SONORISATION,
                PrioriteIncident.FAIBLE, "Les enceintes grésillent."))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cet équipement n’est pas recensé dans cette salle."));
        report(student, "STUDENT", new IncidentRequest(99_999_999L, TypeIncident.AUTRE, null, PrioriteIncident.FAIBLE,
                "La porte ne ferme plus.")).andExpect(status().isNotFound());
        assertTrue(service.mine(student).isEmpty());
    }

    @Test
    void onlyTheReporterSeesTheirReportsAndHistory() throws Exception {
        report(student, "STUDENT", projector()).andExpect(status().isCreated());
        long id = service.mine(student).get(0).id();
        mvc.perform(get("/api/incidents").with(user(student).roles("STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/incidents").with(user(teacher).roles("TEACHER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/incidents/" + id + "/historique").with(user(student).roles("STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].statut").value("SIGNALE"));
        mvc.perform(get("/api/incidents/" + id + "/historique").with(user(teacher).roles("TEACHER")))
                .andExpect(status().isNotFound());
    }

    /** SC-52 : avertissement sur la fiche de salle et équipement hors service exclu du filtre, jusqu'à la clôture. */
    @Test
    void openIncidentsWarnOnTheRoomAndHideTheBrokenEquipmentFromSearches() throws Exception {
        var admin = "admin-" + UUID.randomUUID() + "@usms.ac.ma";
        activate(accounts.administrator(admin, "test", "Test", "Admin"));
        var search = "/api/salles?batiment=" + room.getBatiment() + "&equipement=";
        mvc.perform(get(search + "PROJECTEUR").with(user(teacher).roles("TEACHER")))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].incidents.length()").value(0));

        long id = service.report(projector(), student).incident().id();
        mvc.perform(get("/api/salles/" + room.getId()).with(user(teacher).roles("TEACHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidents.length()").value(1))
                .andExpect(jsonPath("$.incidents[0].equipement").value("PROJECTEUR"))
                .andExpect(jsonPath("$.incidents[0].statut").value("SIGNALE"));
        mvc.perform(get(search + "PROJECTEUR").with(user(teacher).roles("TEACHER")))
                .andExpect(jsonPath("$.length()").value(0));
        // Les autres équipements de la salle restent utilisables.
        mvc.perform(get(search + "CLIMATISEUR").with(user(teacher).roles("TEACHER")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].incidents[0].equipement").value("PROJECTEUR"));

        service.reject(id, "Le projecteur fonctionne, télécommande déchargée.", admin);
        mvc.perform(get("/api/salles/" + room.getId()).with(user(teacher).roles("TEACHER")))
                .andExpect(jsonPath("$.incidents.length()").value(0));
        mvc.perform(get(search + "PROJECTEUR").with(user(teacher).roles("TEACHER")))
                .andExpect(jsonPath("$.length()").value(1));
    }
}
