package ma.ensa.smartcampus.model;

public enum ReservationEvent {
    CONFIRMATION, MODIFICATION, ANNULATION, PRIORITE,
    DEMANDE, APPROBATION, REFUS, ANNULATION_ADMIN, LIBERATION,
    /** Récapitulatif unique d'une série récurrente (SC-34). */
    SERIE, SERIE_ANNULATION,
    /** Salle devenue indisponible après un incident (SC-43). */
    INDISPONIBILITE
}
