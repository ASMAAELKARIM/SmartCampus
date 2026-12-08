package ma.ensa.smartcampus.dto;

import java.time.LocalDateTime;
import java.util.List;
import ma.ensa.smartcampus.model.TypeEquipement;

public record RoomDetails(Long id, String nom, Integer capacite, List<TypeEquipement> equipements,
        LocalDateTime dateCreation, LocalDateTime dateModification, String batiment, Boolean accessiblePmr,
        boolean prioriteEnseignantRequise, boolean validationRequise, List<RoomAlert> incidents) {

    public RoomDetails(Long id, String nom, Integer capacite, List<TypeEquipement> equipements,
            LocalDateTime dateCreation, LocalDateTime dateModification, String batiment, Boolean accessiblePmr,
            boolean prioriteEnseignantRequise, boolean validationRequise) {
        this(id, nom, capacite, equipements, dateCreation, dateModification, batiment, accessiblePmr,
                prioriteEnseignantRequise, validationRequise, List.of());
    }

    /** SC-52 : copie de la fiche avec les incidents ouverts de la salle. */
    public RoomDetails withIncidents(List<RoomAlert> alerts) {
        return new RoomDetails(id, nom, capacite, equipements, dateCreation, dateModification, batiment, accessiblePmr,
                prioriteEnseignantRequise, validationRequise, alerts);
    }
}
