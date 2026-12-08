package ma.ensa.smartcampus.dto;

import java.time.LocalDate;
import ma.ensa.smartcampus.model.CategorieObjet;
import ma.ensa.smartcampus.model.StatutObjet;
import ma.ensa.smartcampus.model.TypeAnnonce;

/** Vue publique d'une annonce : jamais l'auteur, jamais le détail caché (SC-39, RG08). */
public record ObjetSummary(long id, String reference, TypeAnnonce type, CategorieObjet categorie, String titre,
        String description, String lieu, String salle, LocalDate date, StatutObjet statut, boolean photo) {}
