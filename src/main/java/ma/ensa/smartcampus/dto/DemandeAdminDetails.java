package ma.ensa.smartcampus.dto;

import java.time.Instant;
import ma.ensa.smartcampus.model.StatutDemande;

/** SC-40 : demande vue par l'administrateur, avec le détail caché de l'objet pour comparer à la preuve. */
public record DemandeAdminDetails(long id, ObjetSummary objet, String detailCache, String demandeur,
        String demandeurEmail, String preuve, StatutDemande statut, String motif, String decideur,
        Instant dateDemande, Instant dateDecision) {}
