package ma.ensa.smartcampus.dto;

import java.time.LocalDateTime;
import java.util.List;
import ma.ensa.smartcampus.model.TypeEquipement;

public record RoomDetails(Long id, String nom, Integer capacite, List<TypeEquipement> equipements,
        LocalDateTime dateCreation, LocalDateTime dateModification, String batiment, Boolean accessiblePmr,
        boolean prioriteEnseignantRequise, boolean validationRequise) {}
