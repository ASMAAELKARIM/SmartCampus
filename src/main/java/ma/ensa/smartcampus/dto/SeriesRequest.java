package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.time.LocalTime;

/** Série hebdomadaire : même salle et mêmes heures, du premier au dernier jour, toutes les N semaines. */
public record SeriesRequest(
        @NotNull @Positive Long salleId,
        @NotNull(message = "Indiquez la date de la première séance.") LocalDate dateDebut,
        @NotNull(message = "Indiquez la date de fin de la série.") LocalDate dateFin,
        @NotNull(message = "Indiquez l’heure de début.") LocalTime heureDebut,
        @NotNull(message = "Indiquez l’heure de fin.") LocalTime heureFin,
        @Min(value = 1, message = "La fréquence va d’une à quatre semaines.")
        @Max(value = 4, message = "La fréquence va d’une à quatre semaines.") Integer intervalleSemaines) {

    public int intervalle() {
        return intervalleSemaines == null ? 1 : intervalleSemaines;
    }
}
