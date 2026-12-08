package ma.ensa.smartcampus.dto;

import java.time.LocalDate;
import ma.ensa.smartcampus.model.CategorieObjet;
import ma.ensa.smartcampus.model.StatutObjet;
import ma.ensa.smartcampus.model.TypeAnnonce;
import org.springframework.format.annotation.DateTimeFormat;

/** SC-39 : critères de recherche ; sans statut, seules les annonces actives sont proposées. */
public record ObjetFilter(TypeAnnonce type, CategorieObjet categorie, String q, String lieu,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
        StatutObjet statut, Integer page) {}
