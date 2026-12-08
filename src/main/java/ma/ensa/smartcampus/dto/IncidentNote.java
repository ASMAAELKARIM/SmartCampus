package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Texte obligatoire : motif d'un rejet ou note de résolution. */
public record IncidentNote(
        @NotBlank(message = "Ce texte est obligatoire.") @Size(max = 500, message = "500 caractères au plus.")
        String note) {}
