package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.IncidentDetails;
import ma.ensa.smartcampus.dto.IncidentHistoryEntry;
import ma.ensa.smartcampus.dto.IncidentNote;
import ma.ensa.smartcampus.service.IncidentService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/** SC-51 : le technicien consulte et fait avancer les interventions qui lui sont assignées. */
@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/technicien/interventions", produces = MediaType.APPLICATION_JSON_VALUE)
public class TechnicianController {
    private final IncidentService service;

    @GetMapping
    public List<IncidentDetails> mine(Principal actor) {
        return service.assignedTo(actor.getName());
    }

    @GetMapping("/{id}/historique")
    public List<IncidentHistoryEntry> history(@PathVariable long id, Principal actor) {
        return service.technicianHistory(id, actor.getName());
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
