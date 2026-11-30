package ma.ensa.smartcampus.entity;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.NoArgsConstructor;

@Entity
@DiscriminatorValue("SUPERADMIN")
@NoArgsConstructor
public class SuperAdministrateur extends Utilisateur {}
