package ma.ensa.smartcampus.dto;

import java.time.Instant;
import ma.ensa.smartcampus.model.StatutIncident;

public record IncidentHistoryEntry(StatutIncident statut, String note, String auteur, Instant dateAction) {}
