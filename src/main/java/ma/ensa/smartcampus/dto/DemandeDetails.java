package ma.ensa.smartcampus.dto;

import java.time.Instant;
import ma.ensa.smartcampus.model.StatutDemande;
import ma.ensa.smartcampus.model.StatutObjet;

/** Demande de restitution vue par son auteur ; objetStatut indique si l'objet a été remis. */
public record DemandeDetails(long id, long objetId, String reference, String titre, String preuve,
        StatutDemande statut, String motif, Instant dateDemande, Instant dateDecision, StatutObjet objetStatut) {}
