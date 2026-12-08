package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import ma.ensa.smartcampus.model.CategorieObjet;
import ma.ensa.smartcampus.model.TypeAnnonce;

/** SC-38 : déclaration ou modification d'une annonce. detailCache est obligatoire pour un objet trouvé. */
public record ObjetRequest(
        @NotNull(message = "Indiquez s’il s’agit d’un objet perdu ou trouvé.") TypeAnnonce type,
        @NotNull(message = "Choisissez une catégorie.") CategorieObjet categorie,
        @NotBlank(message = "Donnez un titre à l’annonce.") @Size(max = 120) String titre,
        @NotBlank(message = "Décrivez l’objet.") @Size(min = 10, max = 1000,
                message = "La description doit contenir entre 10 et 1000 caractères.") String description,
        @NotBlank(message = "Indiquez le lieu.") @Size(max = 120) String lieu,
        Long salleId,
        @NotNull(message = "Indiquez la date.") LocalDate date,
        @Size(max = 500) String detailCache) {}
