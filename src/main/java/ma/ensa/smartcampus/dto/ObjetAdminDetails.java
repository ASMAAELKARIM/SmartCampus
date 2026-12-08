package ma.ensa.smartcampus.dto;

import java.time.Instant;

/** Annonce vue par l'administrateur : auteur, détail caché et demandes en attente. */
public record ObjetAdminDetails(ObjetSummary objet, String auteur, String detailCache, Instant dateDeclaration,
        Instant dateCloture, long demandesEnAttente) {}
