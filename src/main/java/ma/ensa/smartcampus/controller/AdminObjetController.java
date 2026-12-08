package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.DemandeAdminDetails;
import ma.ensa.smartcampus.dto.ObjetAdminDetails;
import ma.ensa.smartcampus.dto.ObjetHistoryEntry;
import ma.ensa.smartcampus.dto.ObjetNote;
import ma.ensa.smartcampus.model.StatutDemande;
import ma.ensa.smartcampus.model.StatutObjet;
import ma.ensa.smartcampus.service.ObjetService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/** SC-40 : le bureau de l'administration vérifie les demandes et remet les objets. */
@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/admin/objets", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminObjetController {
    private final ObjetService service;

    @GetMapping
    public List<ObjetAdminDetails> list(@RequestParam(required = false) StatutObjet statut) {
        return service.adminList(statut);
    }

    @GetMapping("/demandes")
    public List<DemandeAdminDetails> claims(@RequestParam(required = false) StatutDemande statut) {
        return service.adminClaims(statut);
    }

    @PostMapping("/demandes/{id}/acceptation")
    public DemandeAdminDetails accept(@PathVariable long id, Principal actor) {
        return service.accept(id, actor.getName());
    }

    @PostMapping(path = "/demandes/{id}/refus", consumes = MediaType.APPLICATION_JSON_VALUE)
    public DemandeAdminDetails refuse(@PathVariable long id, @Valid @RequestBody ObjetNote motif, Principal actor) {
        return service.refuse(id, motif.note(), actor.getName());
    }

    @PostMapping("/demandes/{id}/restitution")
    public DemandeAdminDetails handOver(@PathVariable long id, Principal actor) {
        return service.handOver(id, actor.getName());
    }

    @PostMapping(path = "/{id}/cloture", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ObjetAdminDetails close(@PathVariable long id, @Valid @RequestBody ObjetNote motif, Principal actor) {
        return service.adminClose(id, motif.note(), actor.getName());
    }

    @GetMapping("/{id}/historique")
    public List<ObjetHistoryEntry> history(@PathVariable long id) {
        return service.adminHistory(id);
    }
}
