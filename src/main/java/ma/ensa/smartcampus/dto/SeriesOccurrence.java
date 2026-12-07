package ma.ensa.smartcampus.dto;

import java.time.LocalDateTime;

/** Une date de la série et ce qui se passera (aperçu) ou s'est passé (réservation). */
public record SeriesOccurrence(LocalDateTime debut, LocalDateTime fin, Etat etat, String motif) {
    public enum Etat {
        /** Salle libre : réservation confirmée. */
        LIBRE,
        /** Occupée par des étudiants : la priorité enseignant les remplacera. */
        PRIORITAIRE,
        /** Salle soumise à validation : la date attendra un administrateur. */
        VALIDATION,
        /** Impossible (déjà réservée, bloquée, trop lointaine…) : la date est ignorée. */
        INDISPONIBLE
    }
}
