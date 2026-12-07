package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.AdminReservationDetails;
import ma.ensa.smartcampus.dto.ReservationDecision;
import ma.ensa.smartcampus.model.StatutReservation;
import ma.ensa.smartcampus.service.ReservationService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/** Supervision des réservations : file des cas exceptionnels et annulation motivée. */
@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/admin/reservations", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminReservationController {
    private final ReservationService service;

    @GetMapping
    public List<AdminReservationDetails> list(@RequestParam(required = false) StatutReservation statut) {
        return service.adminList(statut);
    }

    @PostMapping("/{id}/approuver")
    public AdminReservationDetails approve(@PathVariable long id, Principal actor) {
        return service.approve(id, actor.getName());
    }

    @PostMapping(path = "/{id}/refuser", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AdminReservationDetails refuse(@PathVariable long id, @Valid @RequestBody ReservationDecision decision,
            Principal actor) {
        return service.refuse(id, decision.motif(), actor.getName());
    }

    @PostMapping(path = "/{id}/annuler", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AdminReservationDetails cancel(@PathVariable long id, @Valid @RequestBody ReservationDecision decision,
            Principal actor) {
        return service.adminCancel(id, decision.motif(), actor.getName());
    }
}
