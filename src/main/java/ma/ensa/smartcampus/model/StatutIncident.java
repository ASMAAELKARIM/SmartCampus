package ma.ensa.smartcampus.model;

import java.util.Set;

/** Cycle de vie : SIGNALE → EN_COURS → RESOLU, ou REJETE (doublon, faux problème). */
public enum StatutIncident {
    SIGNALE, EN_COURS, RESOLU, REJETE;

    /** Statuts d'un incident encore ouvert. */
    public static final Set<StatutIncident> OUVERTS = Set.of(SIGNALE, EN_COURS);

    public boolean ouvert() {
        return OUVERTS.contains(this);
    }
}
