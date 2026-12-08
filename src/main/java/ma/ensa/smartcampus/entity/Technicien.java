package ma.ensa.smartcampus.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.NoArgsConstructor;

/** Technicien de maintenance (SC-50) : traite les interventions qui lui sont assignées. */
@Entity
@DiscriminatorValue("TECHNICIAN")
@NoArgsConstructor
public class Technicien extends Utilisateur {
}
