package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.ReservationDetails;
import ma.ensa.smartcampus.dto.ReservationRequest;
import ma.ensa.smartcampus.service.ReservationService;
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

    @GetMapping
    public List<ReservationDetails> timetable(Principal actor) {
        return service.timetable(actor.getName());
    }

    @GetMapping("/{id}")
    public ReservationDetails get(@PathVariable long id, Principal actor) {
        return service.get(id, actor.getName());
    }
}
