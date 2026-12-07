package ma.ensa.smartcampus.model;

import java.util.Set;

public enum StatutReservation {
    /** Réservation acceptée automatiquement ou par un administrateur. */
    CONFIRMEE,
    /** Cas exceptionnel (salle sensible, quota dépassé) en attente d'un administrateur. */
    EN_ATTENTE,
    REFUSEE,
    /** Annulée par son titulaire ou par un administrateur. */
    ANNULEE,
    /** Remplacée par la réservation prioritaire d'un enseignant. */
    REMPLACEE,
    /** Libérée automatiquement faute de présence confirmée. */
    LIBEREE;

    /** Statuts qui occupent la salle. */
    public static final Set<StatutReservation> ACTIFS = Set.of(CONFIRMEE, EN_ATTENTE);

    public boolean actif() {
        return ACTIFS.contains(this);
    }
}
