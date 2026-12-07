package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.BookingQuota;
import ma.ensa.smartcampus.dto.ReservationDetails;
import ma.ensa.smartcampus.dto.ReservationHistoryEntry;
import ma.ensa.smartcampus.dto.ReservationRequest;
import ma.ensa.smartcampus.dto.SeriesOccurrence;
import ma.ensa.smartcampus.dto.SeriesRequest;
import ma.ensa.smartcampus.dto.SeriesResult;
import ma.ensa.smartcampus.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/reservations", produces = MediaType.APPLICATION_JSON_VALUE)
public class ReservationController {
    private final ReservationService service;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ReservationDetails> create(@Valid @RequestBody ReservationRequest request, Principal actor) {
        var booking = service.create(request, actor.getName());
        var location = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}").buildAndExpand(booking.id()).toUri();
        return ResponseEntity.created(location).body(booking);
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ReservationDetails update(@PathVariable long id, @Valid @RequestBody ReservationRequest request, Principal actor) {
        return service.update(id, request, actor.getName());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancel(@PathVariable long id, Principal actor) {
        service.cancel(id, actor.getName());
        return ResponseEntity.noContent().build();
    }

    /** SC-34 : aperçu date par date d'une série, sans rien réserver. */
    @PostMapping(path = "/series/apercu", consumes = MediaType.APPLICATION_JSON_VALUE)
    public List<SeriesOccurrence> previewSeries(@Valid @RequestBody SeriesRequest request, Principal actor) {
        return service.previewSeries(request, actor.getName());
    }

    @PostMapping(path = "/series", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SeriesResult createSeries(@Valid @RequestBody SeriesRequest request, Principal actor) {
        return service.createSeries(request, actor.getName());
    }

    @DeleteMapping("/series/{serieId}")
    public ResponseEntity<Void> cancelSeries(@PathVariable long serieId, Principal actor) {
        service.cancelSeries(serieId, actor.getName());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/presence")
    public ReservationDetails checkIn(@PathVariable long id, Principal actor) {
        return service.checkIn(id, actor.getName());
    }

    @GetMapping
    public List<ReservationDetails> timetable(Principal actor) {
        return service.timetable(actor.getName());
    }

    @GetMapping("/quota")
    public BookingQuota quota(Principal actor) {
        return service.quota(actor.getName());
    }

    @GetMapping("/{id}")
    public ReservationDetails get(@PathVariable long id, Principal actor) {
        return service.get(id, actor.getName());
    }

    @GetMapping("/{id}/historique")
    public List<ReservationHistoryEntry> history(@PathVariable long id, Principal actor) {
        return service.history(id, actor.getName());
    }
}
