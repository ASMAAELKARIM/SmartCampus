package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.*;
import java.util.Set;
import ma.ensa.smartcampus.model.TypeEquipement;

public record RoomRequest(
        @NotBlank @Size(min = 2, max = 100) String nom,
        @NotNull @Positive Integer capacite,
        Set<@NotNull TypeEquipement> equipements,
        @NotBlank @Size(max = 100) String batiment,
        Boolean accessiblePmr,
        Boolean validationRequise) {

    public RoomRequest(String nom, Integer capacite, Set<TypeEquipement> equipements, String batiment,
            Boolean accessiblePmr) {
        this(nom, capacite, equipements, batiment, accessiblePmr, null);
    }
}
