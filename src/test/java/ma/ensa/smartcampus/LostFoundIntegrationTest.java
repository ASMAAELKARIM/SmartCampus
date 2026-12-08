package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import ma.ensa.smartcampus.dto.ObjetFilter;
import ma.ensa.smartcampus.dto.ObjetRequest;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import ma.ensa.smartcampus.model.*;
import ma.ensa.smartcampus.repository.*;
import ma.ensa.smartcampus.service.AccountCreationService;
import ma.ensa.smartcampus.service.ObjetService;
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

/** SC-38, SC-39, SC-40, SC-56, SC-57 : objets perdus et trouvés, de la déclaration à la restitution. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lost-found;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class LostFoundIntegrationTest {
    static final LocalDate TODAY = LocalDate.now(ZoneId.of("Africa/Casablanca"));
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D};

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ObjetService service;
    @Autowired AccountCreationService accounts;
    @Autowired UserRepository users;
    @Autowired ObjetRepository objets;
    @Autowired ObjetMailRepository mails;
    @Autowired DemandeRestitutionRepository demandes;
    @MockBean JavaMailSender smtp;
    String finder;
    String owner;
    String other;
    String admin;
    String tag;

    @BeforeEach
    void setup() {
        var suffix = UUID.randomUUID().toString();
        tag = suffix.substring(0, 8);
        finder = "finder-" + suffix + "@usms.ac.ma";
        owner = "owner-" + suffix + "@usms.ac.ma";
        other = "other-" + suffix + "@usms.ac.ma";
        admin = "admin-" + suffix + "@usms.ac.ma";
        activate(accounts.student(finder, "test", "Fatima", "Trouveuse", "F" + tag, "Sciences"));
        activate(accounts.student(owner, "test", "Omar", "Proprietaire", "O" + tag, "Sciences"));
        activate(accounts.teacher(other, "test", "Nadia", "Autre", "N" + tag, "Sciences"));
        activate(accounts.administrator(admin, "test", "Test", "Admin"));
    }

    private void activate(Utilisateur user) {
        user.setStatus(AccountStatus.ACTIF);
        user.setEmailVerifiedAt(Instant.now());
        users.saveAndFlush(user);
    }

    private ObjetRequest found(String titre, CategorieObjet categorie, LocalDate date) {
        return new ObjetRequest(TypeAnnonce.TROUVE, categorie, titre + " " + tag, "Trouvé sur une table près de la fenêtre.",
                "Bibliothèque " + tag, null, date, "Coque bleue avec un autocollant de chat");
    }

    private ObjetRequest lost(String titre, CategorieObjet categorie, LocalDate date) {
        return new ObjetRequest(TypeAnnonce.PERDU, categorie, titre + " " + tag, "Perdu entre la bibliothèque et l'amphi.",
                "Bibliothèque " + tag, null, date, null);
    }

    private long phoneFound() {
        return service.declare(found("Téléphone noir", CategorieObjet.ELECTRONIQUE, TODAY.minusDays(1)), finder).objet().id();
    }

    @Test
    void declarationChecksTheRulesAndOnlyTheAuthorEditsTheAd() throws Exception {
        // Objet trouvé sans détail caché : refusé.
        var noHiddenDetail = new ObjetRequest(TypeAnnonce.TROUVE, CategorieObjet.CLES, "Clés", "Trousseau de trois clés.",
                "Parking B", null, TODAY, " ");
        mvc.perform(post("/api/objets").with(user(finder).roles("STUDENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(noHiddenDetail)))
                .andExpect(status().isBadRequest());
        assertThrows(RequeteInvalideException.class,
                () -> service.declare(lost("Sac", CategorieObjet.SACS, TODAY.plusDays(1)), owner), "date future");

        mvc.perform(post("/api/objets").with(user(finder).roles("STUDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(found("Téléphone noir", CategorieObjet.ELECTRONIQUE, TODAY))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.objet.reference").value(org.hamcrest.Matchers.matchesPattern("OBJ-\\d{4}-\\d{4}")))
                .andExpect(jsonPath("$.objet.statut").value("OUVERT"))
                .andExpect(jsonPath("$.mine").value(true))
                .andExpect(jsonPath("$.detailCache").value("Coque bleue avec un autocollant de chat"));

        long id = phoneFound();
        var edit = new ObjetRequest(TypeAnnonce.TROUVE, CategorieObjet.ELECTRONIQUE, "Téléphone noir (Samsung)",
                "Trouvé sur une table près de la fenêtre.", "Bibliothèque", null, TODAY, "Coque bleue");
        assertThrows(AccessDeniedException.class, () -> service.update(id, edit, other));
        assertEquals("Téléphone noir (Samsung)", service.update(id, edit, finder).objet().titre());
        assertEquals(StatutObjet.CLOTURE, service.withdraw(id, finder).objet().statut());
        assertThrows(ConflitException.class, () -> service.update(id, edit, finder));
    }

    @Test
    void photosAreCheckedByContentAndNeverAllowedForIdentityPapers() throws Exception {
        long id = phoneFound();
        mvc.perform(put("/api/objets/" + id + "/photo").with(user(finder).roles("STUDENT"))
                        .contentType(MediaType.IMAGE_PNG).content(PNG))
                .andExpect(status().isOk()).andExpect(jsonPath("$.objet.photo").value(true));
        mvc.perform(get("/api/objets/" + id + "/photo").with(user(other).roles("TEACHER")))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(PNG));
        // Un fichier qui se dit PNG sans en être un, ou trop lourd, ou envoyé par un autre : refusé.
        mvc.perform(put("/api/objets/" + id + "/photo").with(user(finder).roles("STUDENT"))
                        .contentType(MediaType.IMAGE_PNG).content("<script>alert(1)</script>".getBytes()))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/objets/" + id + "/photo").with(user(finder).roles("STUDENT"))
                        .contentType(MediaType.IMAGE_JPEG).content(new byte[ObjetService.MAX_PHOTO_BYTES + 1]))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/objets/" + id + "/photo").with(user(other).roles("TEACHER"))
                        .contentType(MediaType.IMAGE_PNG).content(PNG))
                .andExpect(status().isForbidden());

        long card = service.declare(found("Carte d'étudiant", CategorieObjet.PAPIERS, TODAY), finder).objet().id();
        assertThrows(RequeteInvalideException.class, () -> service.setPhoto(card, PNG, finder));
        // Passer une annonce avec photo en « Cartes et papiers » supprime la photo.
        var asPapers = new ObjetRequest(TypeAnnonce.TROUVE, CategorieObjet.PAPIERS, "Portefeuille", "Portefeuille avec papiers.",
                "Bibliothèque", null, TODAY, "Coque bleue");
        assertFalse(service.update(id, asPapers, finder).objet().photo());
    }

    @Test
    void searchShowsNoPersonalDataNorHiddenDetailAndFilters() throws Exception {
        long phone = phoneFound();
        service.declare(lost("Écharpe rouge", CategorieObjet.VETEMENTS, TODAY), owner);
        mvc.perform(get("/api/objets").param("q", tag).with(user(other).roles("TEACHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].detailCache").doesNotExist())
                .andExpect(jsonPath("$.items[0].auteur").doesNotExist())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("autocollant"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(finder))));
        mvc.perform(get("/api/objets/" + phone).with(user(other).roles("TEACHER")))
                .andExpect(jsonPath("$.mine").value(false)).andExpect(jsonPath("$.detailCache").doesNotExist());

        var onlyFound = service.search(new ObjetFilter(TypeAnnonce.TROUVE, null, tag, null, null, null, null, 0));
        assertEquals(1, onlyFound.total());
        assertEquals(1, service.search(new ObjetFilter(null, CategorieObjet.VETEMENTS, tag, null, null, null, null, 0)).total());
        assertEquals(0, service.search(new ObjetFilter(null, null, tag, null, TODAY.plusDays(1), null, null, 0)).total());
        service.withdraw(phone, finder);
        assertEquals(1, service.search(new ObjetFilter(null, null, tag, null, null, null, null, 0)).total(),
                "une annonce close n'est plus proposée");
    }

    @Test
    void matchingSuggestsFoundItemsOfTheSameCategoryFoundAfterTheLoss() {
        long lostPhone = service.declare(lost("Téléphone noir", CategorieObjet.ELECTRONIQUE, TODAY.minusDays(3)), owner)
                .objet().id();
        long goodMatch = service.declare(found("Téléphone noir", CategorieObjet.ELECTRONIQUE, TODAY.minusDays(1)), finder)
                .objet().id();
        long weakMatch = service.declare(new ObjetRequest(TypeAnnonce.TROUVE, CategorieObjet.ELECTRONIQUE, "Écouteurs",
                "Écouteurs sans fil blancs.", "Amphi A", null, TODAY, "Étui rayé"), finder).objet().id();
        long foundBefore = service.declare(found("Téléphone noir", CategorieObjet.ELECTRONIQUE, TODAY.minusDays(10)), finder)
                .objet().id();
        long otherCategory = service.declare(found("Téléphone noir", CategorieObjet.SACS, TODAY), finder).objet().id();

        var ids = service.matches(lostPhone, owner).stream().map(m -> m.id()).toList();
        assertEquals(goodMatch, ids.get(0), "même lieu et mêmes mots en premier");
        assertTrue(ids.contains(weakMatch));
        assertFalse(ids.contains(foundBefore), "trouvé avant la perte");
        assertFalse(ids.contains(otherCategory));
        assertThrows(ma.ensa.smartcampus.exception.RessourceIntrouvableException.class,
                () -> service.matches(lostPhone, other), "réservé à l'auteur");
    }

    @Test
    void claimIsVerifiedPrivatelyThenHandedOverAtTheDesk() throws Exception {
        long id = phoneFound();
        assertThrows(RequeteInvalideException.class, () -> service.claim(id, "C'est mon téléphone noir.", finder));

        // Une première demande peu convaincante est refusée : l'objet redevient ouvert.
        var weak = service.claim(id, "Je pense que c'est le mien, il est noir.", other);
        assertEquals(StatutObjet.EN_VERIFICATION, service.get(id, owner).objet().statut());
        assertThrows(ConflitException.class, () -> service.claim(id, "Je pense que c'est le mien, il est noir.", other));
        assertThrows(ConflitException.class, () -> service.update(id,
                found("Téléphone", CategorieObjet.ELECTRONIQUE, TODAY), finder), "plus modifiable pendant la vérification");

        mvc.perform(get("/api/admin/objets/demandes").with(user(owner).roles("STUDENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/objets/demandes").with(user(admin).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + weak.id() + ")].detailCache").value("Coque bleue avec un autocollant de chat"))
                .andExpect(jsonPath("$[?(@.id == " + weak.id() + ")].preuve").value("Je pense que c'est le mien, il est noir."));
        mvc.perform(post("/api/admin/objets/demandes/" + weak.id() + "/refus").with(user(admin).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("note", "La description ne correspond pas."))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("REFUSEE"));
        assertEquals(StatutObjet.OUVERT, service.get(id, owner).objet().statut());

        // Le vrai propriétaire décrit le détail caché ; une autre demande reste en attente.
        var real = service.claim(id, "Téléphone noir avec une coque bleue et un autocollant de chat.", owner);
        var late = service.claim(id, "Téléphone noir, je l'ai perdu hier.", other);
        assertEquals(StatutDemande.EN_ATTENTE, service.get(id, owner).maDemande().statut());
        assertThrows(ConflitException.class, () -> service.handOver(real.id(), admin), "accepter avant de remettre");
        service.accept(real.id(), admin);
        assertThrows(ConflitException.class, () -> service.accept(late.id(), admin), "une seule demande acceptée");
        var done = service.handOver(real.id(), admin);
        assertEquals(StatutDemande.ACCEPTEE, done.statut());
        assertEquals(StatutObjet.RESTITUE, done.objet().statut());
        assertEquals(StatutDemande.REFUSEE, demandes.findById(late.id()).orElseThrow().getStatut());

        var events = mails.findAll().stream().filter(m -> m.getObjet().getId() == id).map(m -> m.getEvenement() + ":" + m.getDestinataire()).toList();
        assertTrue(events.contains("ACCEPTATION:" + owner));
        assertTrue(events.contains("RESTITUTION:" + owner));
        assertTrue(events.contains("REMERCIEMENT:" + finder));
        assertTrue(events.contains("REFUS:" + other));
        assertTrue(service.adminHistory(id).stream().anyMatch(h -> h.note().contains("carte vérifiée") && h.auteur().equals(admin)));
        // L'objet restitué n'est plus visible pour les autres.
        mvc.perform(get("/api/objets/" + id).with(user(other).roles("TEACHER"))).andExpect(status().isNotFound());
    }

    @Test
    void someoneWhoFindsALostItemWarnsItsAuthorOnce() {
        long id = service.declare(lost("Écharpe rouge", CategorieObjet.VETEMENTS, TODAY), owner).objet().id();
        assertThrows(RequeteInvalideException.class, () -> service.reportFound(id, owner));
        assertThrows(RequeteInvalideException.class, () -> service.claim(id, "C'est mon écharpe rouge.", other));
        service.reportFound(id, other);
        assertThrows(ConflitException.class, () -> service.reportFound(id, other));
        assertTrue(mails.findAll().stream().anyMatch(m -> m.getObjet().getId() == id
                && m.getEvenement() == ObjetEvent.SIGNALE_TROUVE && m.getDestinataire().equals(owner)));
    }

    @Test
    void adsWithoutFollowUpCloseAfterNinetyDaysExceptDuringVerification() {
        long old = service.declare(lost("Parapluie", CategorieObjet.AUTRE, TODAY.minusDays(100)), owner).objet().id();
        long recent = service.declare(lost("Casquette", CategorieObjet.VETEMENTS, TODAY.minusDays(89)), owner).objet().id();
        long verifying = phoneFound();
        service.claim(verifying, "Téléphone noir avec une coque bleue.", owner);
        for (var entry : Map.of(old, 91L, recent, 89L, verifying, 120L).entrySet()) {
            var objet = objets.findById(entry.getKey()).orElseThrow();
            objet.setDateDeclaration(Instant.now().minus(entry.getValue(), ChronoUnit.DAYS));
            objets.saveAndFlush(objet);
        }

        service.closeExpired();

        assertEquals(StatutObjet.CLOTURE, objets.findById(old).orElseThrow().getStatut());
        assertEquals(StatutObjet.OUVERT, objets.findById(recent).orElseThrow().getStatut());
        assertEquals(StatutObjet.EN_VERIFICATION, objets.findById(verifying).orElseThrow().getStatut());
        assertTrue(mails.findAll().stream().anyMatch(m -> m.getObjet().getId() == old && m.getEvenement() == ObjetEvent.CLOTURE));
    }
}
