package ma.ensa.smartcampus.model;

import java.util.Set;

/** Cycle de vie d'une annonce (diagramme : StatutObjet), complété par CLOTURE (retrait, modération, 90 jours). */
public enum StatutObjet {
    OUVERT, EN_VERIFICATION, RESTITUE, CLOTURE;

    /** Annonces encore actives, proposées par défaut dans la recherche. */
    public static final Set<StatutObjet> ACTIFS = Set.of(OUVERT, EN_VERIFICATION);
}
