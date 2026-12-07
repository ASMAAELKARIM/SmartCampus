package ma.ensa.smartcampus.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Demande de réinitialisation du mot de passe. Seule l'empreinte du jeton est conservée ;
 * sa copie chiffrée n'existe que le temps d'envoyer le courriel.
 */
@Entity
@Table(name = "password_resets")
@Getter
@Setter
@NoArgsConstructor
public class PasswordReset {

    @Id
    private Long userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private Utilisateur user;

    private String tokenHash;
    private Instant expiresAt;
    private String encryptedMailToken;
    private Instant nextMailAttemptAt;
    private Instant lastRequestedAt;
}
