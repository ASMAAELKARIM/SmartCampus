package ma.ensa.smartcampus;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Set;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.TypeEquipement;
import ma.ensa.smartcampus.repository.RoomRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RoomCatalogIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired RoomRepository rooms;

    @Autowired ObjectMapper json;

    private static final String ROOM = """
            {"nom":"A-101","batiment":"A","capacite":40,"accessiblePmr":true,"equipements":["PROJECTEUR"]}
            """;

    private static final String START = "2050-03-15T10:00";
    private static final String END = "2050-03-15T12:00";

    private byte[] block(String start, String end) throws Exception {
        return json.writeValueAsBytes(java.util.Map.of("debut", start, "fin", end, "motif", "Maintenance du projecteur"));
    }

    @ParameterizedTest
    @WithMockUser(roles = "STUDENT")
    @CsvSource({
            "2050-03-15T08:00,2050-03-15T12:00,200",
            "2050-03-15T14:00,2050-03-15T18:00,200",
            "2050-03-15T09:15,2050-03-15T09:45,200",
            "2050-03-15T07:59,2050-03-15T09:00,400",
            "2050-03-15T11:00,2050-03-15T12:00:01,400",
            "2050-03-15T12:00,2050-03-15T14:00,400",
            "2050-03-15T11:30,2050-03-15T14:30,400",
            "2050-03-15T17:00,2050-03-15T18:01,400",
            "2050-03-15T16:00,2050-03-16T09:00,400"
    })
    void rechercheSelonLesHorairesDuCampus(String debut, String fin, int expected) throws Exception {
        mvc.perform(get("/api/salles").param("debut", debut).param("fin", fin)).andExpect(status().is(expected));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void uneMaintenancePeutCouvrirLaPauseEtLibererLaSalleALHeureDeFin() throws Exception {
        var room = rooms.saveAndFlush(new Room("Salle en maintenance", 35, Set.of()));
        mvc.perform(post("/api/admin/salles/{id}/blocages", room.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(block("2050-03-15T09:00", "2050-03-15T15:00")))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/salles").param("debut", "2050-03-15T14:00").param("fin", "2050-03-15T15:00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/salles").param("debut", "2050-03-15T15:00").param("fin", "2050-03-15T16:00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(room.getId()));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void blocageProtegeUniquementLaSalleEtLIntervalleConcernes() throws Exception {
        var room = rooms.saveAndFlush(new Room("Salle bloquée", 35, Set.of()));
        var other = rooms.saveAndFlush(new Room("Salle voisine", 35, Set.of()));
        String url = "/api/admin/salles/" + room.getId() + "/blocages";
        var response = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(block(START, END)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long blockId = json.readTree(response.getContentAsByteArray()).get("id").asLong();
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$[0].motif").value("Maintenance du projecteur"));
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(block("2050-03-15T11:30", "2050-03-15T12:30")))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/salles").with(user("etudiant").roles("STUDENT"))
                        .param("debut", "2050-03-15T11:00").param("fin", "2050-03-15T11:30"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(other.getId()));
        mvc.perform(get("/api/salles").param("debut", "2050-03-15T14:00").param("fin", "2050-03-15T15:00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(delete("/api/admin/salles/{id}/blocages/{bid}", other.getId(), blockId))
                .andExpect(status().isNotFound());
        mvc.perform(delete(url + "/" + blockId).with(user("root").roles("SUPERADMIN"))).andExpect(status().isNoContent());
        mvc.perform(delete(url + "/" + blockId)).andExpect(status().isNoContent());
        mvc.perform(get(url)).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/salles").param("debut", START).param("fin", END)).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(block(START, END))).andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void valideDatesEtDroitsDeBlocage() throws Exception {
        var room = rooms.saveAndFlush(new Room("Salle sécurisée", 40, Set.of()));
        String url = "/api/admin/salles/" + room.getId() + "/blocages";
        for (String role : java.util.List.of("STUDENT","TEACHER")) {
            var actor = user("compte").roles(role);
            mvc.perform(get(url).with(actor)).andExpect(status().isForbidden());
            mvc.perform(post(url).with(actor).contentType(MediaType.APPLICATION_JSON).content(block(START, END)))
                    .andExpect(status().isForbidden());
            mvc.perform(delete(url + "/1").with(actor)).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/salles").param("debut", START)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/salles").param("debut", END).param("fin", START)).andExpect(status().isBadRequest());
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(block(END, END))).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void gereUneSalleEtCombineLesQuatreFiltres() throws Exception {
        var created = mvc.perform(post("/api/salles").contentType(MediaType.APPLICATION_JSON).content(ROOM))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long id = json.readTree(created.getContentAsByteArray()).get("id").asLong();
        String path = "/api/salles/" + id;
        org.junit.jupiter.api.Assertions.assertTrue(created.getHeader("Location").endsWith(path));
        mvc.perform(post("/api/salles").contentType(MediaType.APPLICATION_JSON).content(ROOM))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/salles").contentType(MediaType.APPLICATION_JSON)
                .content(ROOM.replace("\"A\"", "\"B\""))).andExpect(status().isCreated());
        mvc.perform(get("/api/salles").param("batiment", "a").param("capaciteMin", "40")
                .param("equipement", "PROJECTEUR").param("accessiblePmr", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(put(path).with(user("root").roles("SUPERADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content(ROOM.replace("true", "false"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessiblePmr").value(false));
        mvc.perform(delete(path)).andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }

    @Test
    void protegeLesEcrituresEtValideLeBatiment() throws Exception {
        mvc.perform(post("/api/salles").contentType(MediaType.APPLICATION_JSON).content(ROOM))
                .andExpect(status().isUnauthorized());
        for (String role : java.util.List.of("STUDENT", "TEACHER")) {
            var actor = user("compte").roles(role);
            mvc.perform(post("/api/salles").with(actor).contentType(MediaType.APPLICATION_JSON).content(ROOM))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/salles/1").with(actor).contentType(MediaType.APPLICATION_JSON).content(ROOM))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/api/salles/1").with(actor)).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/salles").with(user("admin").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content(ROOM.replace("\"A\"", "\"\""))).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void uneAccessibiliteInconnueEstDistincteDeNonAccessible() throws Exception {
        var legacy = rooms.saveAndFlush(new Room("Historique", 40, Set.of()));
        mvc.perform(get("/api/salles/{id}", legacy.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessiblePmr").isEmpty()).andExpect(jsonPath("$.batiment").isEmpty());
        mvc.perform(get("/api/salles").param("accessiblePmr", "false")).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void pagePubliqueEtApiProtegee() throws Exception {
        mvc.perform(get("/salles")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/api/salles")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/salles/1")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void combineCapaciteInclusiveEtEquipementEtRenvoieLaFicheComplete() throws Exception {
        Room amphi = rooms.save(new Room("Amphi Alpha", 30, Set.of(TypeEquipement.TABLEAU, TypeEquipement.PROJECTEUR)));
        rooms.save(new Room("Petite salle", 12, Set.of(TypeEquipement.PROJECTEUR)));
        rooms.save(new Room("Grande salle", 80, Set.of(TypeEquipement.TABLEAU)));
        rooms.saveAndFlush(new Room("Salle Zeta", 45, Set.of(TypeEquipement.PROJECTEUR)));
        mvc.perform(get("/api/salles").param("capaciteMin", "30").param("equipement", "PROJECTEUR"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].nom").value("Amphi Alpha"))
                .andExpect(jsonPath("$[1].nom").value("Salle Zeta"));
        mvc.perform(get("/api/salles/{id}", amphi.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.capacite").value(30))
                .andExpect(jsonPath("$.equipements", containsInAnyOrder("TABLEAU", "PROJECTEUR")));
        mvc.perform(get("/api/salles").param("capaciteMin", "1000")).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @WithMockUser(roles = "TEACHER")
    void rejetteLesFiltresInvalidesEtSignaleUneSalleIntrouvable() throws Exception {
        mvc.perform(get("/api/salles").param("capaciteMin", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/salles").param("equipement", "INCONNU")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/salles/999999")).andExpect(status().isNotFound());
    }
}
