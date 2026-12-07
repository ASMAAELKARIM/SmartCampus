package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Motif obligatoire quand un administrateur refuse ou annule une réservation. */
public record ReservationDecision(
        @NotBlank(message = "Indiquez un motif.") @Size(max = 300, message = "Le motif est limité à 300 caractères.")
        String motif) {}
