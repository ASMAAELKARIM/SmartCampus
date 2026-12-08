package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Motif d'un refus ou d'une clôture, communiqué par e-mail. */
public record ObjetNote(@NotBlank(message = "Indiquez le motif.") @Size(max = 500) String note) {}
