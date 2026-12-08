package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.IncidentDetails;
import ma.ensa.smartcampus.dto.IncidentHistoryEntry;
import ma.ensa.smartcampus.dto.IncidentReport;
import ma.ensa.smartcampus.dto.IncidentRequest;
import ma.ensa.smartcampus.service.IncidentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** SC-41 : tout compte actif signale un incident et suit ses propres signalements. */
@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/incidents", produces = MediaType.APPLICATION_JSON_VALUE)
public class IncidentController {
    private final IncidentService service;

    /** 201 pour un nouveau signalement, 200 quand le même problème était déjà signalé. */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<IncidentReport> report(@Valid @RequestBody IncidentRequest request, Principal actor) {
        var report = service.report(request, actor.getName());
        return ResponseEntity.status(report.doublon() ? HttpStatus.OK : HttpStatus.CREATED).body(report);
    }

    @GetMapping
    public List<IncidentDetails> mine(Principal actor) {
        return service.mine(actor.getName());
    }

    @GetMapping("/{id}/historique")
    public List<IncidentHistoryEntry> history(@PathVariable long id, Principal actor) {
        return service.history(id, actor.getName());
    }
}
