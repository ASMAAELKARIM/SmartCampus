package ma.ensa.smartcampus.dto;

import java.time.Instant;

/**
 * Fiche d'une annonce pour l'utilisateur connecté. mine : il en est l'auteur ; detailCache n'est renseigné
 * que pour l'auteur ; maDemande : sa propre demande de restitution, s'il en a fait une.
 */
public record ObjetDetails(ObjetSummary objet, boolean mine, String detailCache, Instant dateDeclaration,
        DemandeDetails maDemande) {}
