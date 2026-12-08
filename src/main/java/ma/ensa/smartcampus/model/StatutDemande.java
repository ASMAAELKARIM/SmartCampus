package ma.ensa.smartcampus.model;

import java.util.Set;

/** Décision sur une demande de restitution : plusieurs personnes peuvent réclamer le même objet. */
public enum StatutDemande {
    EN_ATTENTE, ACCEPTEE, REFUSEE;

    /** Demandes encore en cours (en attente de décision, ou acceptée en attente de remise). */
    public static final Set<StatutDemande> ACTIVES = Set.of(EN_ATTENTE, ACCEPTEE);
}
