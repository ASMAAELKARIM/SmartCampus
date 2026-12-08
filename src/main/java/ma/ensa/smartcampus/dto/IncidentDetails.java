package ma.ensa.smartcampus.dto;

import java.time.Instant;
import ma.ensa.smartcampus.model.PrioriteIncident;
import ma.ensa.smartcampus.model.StatutIncident;
import ma.ensa.smartcampus.model.TypeEquipement;
import ma.ensa.smartcampus.model.TypeIncident;

/**
 * Vue d'un incident ; technicien vaut null tant que personne n'est assigné.
 * salleBloquee : la salle est bloquée à cause de cet incident (SC-43) et attend sa réouverture.
 */
public record IncidentDetails(long id, String reference, long salleId, String salle, String batiment,
        TypeIncident type, TypeEquipement equipement, PrioriteIncident priorite, String description,
        StatutIncident statut, String motif, Instant dateDeclaration, Instant dateEnCours, Instant dateResolution,
        String declarant, String technicien, boolean salleBloquee) {}
