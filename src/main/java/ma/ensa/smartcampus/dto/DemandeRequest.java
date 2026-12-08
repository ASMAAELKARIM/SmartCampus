package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** SC-40 : description privée de l'objet par la personne qui le réclame. */
public record DemandeRequest(
        @NotBlank(message = "Décrivez votre objet.") @Size(min = 10, max = 1000,
                message = "La description doit contenir entre 10 et 1000 caractères.") String preuve) {}
