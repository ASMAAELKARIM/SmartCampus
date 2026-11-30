package ma.ensa.smartcampus.controller;

import ma.ensa.smartcampus.dto.DatabaseHealthResponse;
import ma.ensa.smartcampus.dto.HealthResponse;
import ma.ensa.smartcampus.dto.ReadinessResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import ma.ensa.smartcampus.service.DatabaseHealthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api", produces = MediaType.APPLICATION_JSON_VALUE)
public class StatusController {

    private final DatabaseHealthService database;

    /** Sonde de vivacité : répond tant que l'application est en vie. */
    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("UP");
    }

    /** Sonde de disponibilité : échoue si la base de données est injoignable. */
    @GetMapping("/health/ready")
    public ResponseEntity<ReadinessResponse> ready() {
        if (database.isAvailable()) {
            return ResponseEntity.ok(new ReadinessResponse("UP", "UP"));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ReadinessResponse("DOWN", "DOWN"));
    }

    @GetMapping("/db")
    public ResponseEntity<DatabaseHealthResponse> db() {
        if (database.isAvailable()) {
            return ResponseEntity.ok(new DatabaseHealthResponse("UP", 1));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new DatabaseHealthResponse("DOWN", null));
    }
}
