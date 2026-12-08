package ma.ensa.smartcampus.model;

public enum IncidentEvent {
    /** Accusé de réception au déclarant. */
    SIGNALEMENT,
    /** Au technicien : une intervention lui est confiée. */
    ASSIGNATION,
    /** Au déclarant : un technicien a pris l'incident en charge. */
    PRISE_EN_CHARGE,
    RESOLUTION,
    REJET
}
