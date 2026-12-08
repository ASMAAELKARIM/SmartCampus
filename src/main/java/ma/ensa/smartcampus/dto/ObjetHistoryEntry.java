package ma.ensa.smartcampus.dto;

import java.time.Instant;
import ma.ensa.smartcampus.model.StatutObjet;

public record ObjetHistoryEntry(StatutObjet statut, String note, String auteur, Instant dateAction) {}
