package ma.ensa.smartcampus.dto;

/** Réponse à un signalement : doublon = true quand le même problème était déjà ouvert. */
public record IncidentReport(IncidentDetails incident, boolean doublon) {}
