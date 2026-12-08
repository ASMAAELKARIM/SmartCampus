package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.ensa.smartcampus.model.PrioriteIncident;
import ma.ensa.smartcampus.model.TypeEquipement;
import ma.ensa.smartcampus.model.TypeIncident;

/** Signalement d'un incident (SC-41). L'équipement est facultatif. */
public record IncidentRequest(
        @NotNull(message = "Choisissez la salle concernée.") @Positive Long salleId,
        @NotNull(message = "Choisissez le type d’incident.") TypeIncident type,
        TypeEquipement equipement,
        @NotNull(message = "Indiquez une priorité.") PrioriteIncident priorite,
        @NotBlank(message = "Décrivez le problème.")
        @Size(min = 10, max = 1000, message = "La description doit contenir entre 10 et 1000 caractères.")
        String description) {}
