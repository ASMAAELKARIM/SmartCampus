package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import ma.ensa.smartcampus.model.PrioriteIncident;

/** SC-42 : l'administrateur confirme la priorité et assigne un technicien. */
public record IncidentAssignment(
        @NotNull(message = "Choisissez un technicien.") @Positive Long technicienId,
        @NotNull(message = "Indiquez la priorité.") PrioriteIncident priorite) {}
