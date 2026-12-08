package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.AdminReservationDetails;
import ma.ensa.smartcampus.dto.IncidentAssignment;
import ma.ensa.smartcampus.dto.IncidentDetails;
import ma.ensa.smartcampus.dto.IncidentHistoryEntry;
import ma.ensa.smartcampus.dto.IncidentNote;
import ma.ensa.smartcampus.model.StatutIncident;
import ma.ensa.smartcampus.service.IncidentService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/** SC-42 : tri, assignation, rejet et suivi des incidents par un administrateur. */
@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/admin/incidents", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminIncidentController {
    private final IncidentService service;

    @GetMapping
    public List<IncidentDetails> list(@RequestParam(required = false) StatutIncident statut) {
        return service.adminList(statut);
    }

    @GetMapping("/{id}/historique")
    public List<IncidentHistoryEntry> history(@PathVariable long id) {
        return service.adminHistory(id);
    }

    @PutMapping(path = "/{id}/assignation", consumes = MediaType.APPLICATION_JSON_VALUE)
    public IncidentDetails assign(@PathVariable long id, @Valid @RequestBody IncidentAssignment assignment, Principal actor) {
        return service.assign(id, assignment, actor.getName());
    }

    @PostMapping(path = "/{id}/rejet", consumes = MediaType.APPLICATION_JSON_VALUE)
    public IncidentDetails reject(@PathVariable long id, @Valid @RequestBody IncidentNote motif, Principal actor) {
        return service.reject(id, motif.note(), actor.getName());
    }

    /** SC-43 : réservations que le blocage annulerait, affichées avant confirmation. */
    @GetMapping("/{id}/blocage")
    public List<AdminReservationDetails> blockPreview(@PathVariable long id) {
        return service.blockPreview(id);
    }

    @PostMapping("/{id}/blocage")
    public IncidentDetails block(@PathVariable long id, Principal actor) {
        return service.blockRoom(id, actor.getName());
    }

    @PostMapping("/{id}/reouverture")
    public IncidentDetails reopen(@PathVariable long id, Principal actor) {
        return service.reopenRoom(id, actor.getName());
    }

    @PostMapping("/{id}/prise-en-charge")
    public IncidentDetails start(@PathVariable long id, Principal actor) {
        return service.start(id, actor.getName());
    }

    @PostMapping(path = "/{id}/resolution", consumes = MediaType.APPLICATION_JSON_VALUE)
    public IncidentDetails resolve(@PathVariable long id, @Valid @RequestBody IncidentNote note, Principal actor) {
        return service.resolve(id, note.note(), actor.getName());
    }
}
