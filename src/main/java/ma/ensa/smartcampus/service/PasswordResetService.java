package ma.ensa.smartcampus.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.auth.LoginRateLimiter;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.PasswordReset;
import ma.ensa.smartcampus.entity.SuperAdministrateur;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import ma.ensa.smartcampus.repository.PasswordResetRepository;
import ma.ensa.smartcampus.repository.UserRepository;
import org.hibernate.Hibernate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * « Mot de passe oublié » : un lien à usage unique, valable 30 minutes, envoyé par courriel.
 * Les réponses sont identiques que le compte existe ou non, pour ne rien révéler.
 */
@Service
@RequiredArgsConstructor
public class PasswordResetService {
    static final Duration LINK_LIFETIME = Duration.ofMinutes(30);
    static final Duration RESEND_DELAY = Duration.ofSeconds(60);
    private static final String INVALID_LINK = "Lien invalide ou expiré. Refaites une demande de réinitialisation.";

    private final UserRepository users;
    private final PasswordResetRepository resets;
    private final EnrollmentSecrets secrets;
    private final PasswordEncoder passwords;
    private final LoginRateLimiter rateLimiter;
    private final Clock clock;

    /** Prépare l'envoi d'un lien si un compte actif correspond ; ne dit jamais s'il existe. */
    @Transactional
    public void request(String rawEmail) {
        String email = AccountService.normalizeEmail(rawEmail);
        Instant now = clock.instant();
        // Le verrou sur le compte sérialise les demandes simultanées pour une même adresse.
        users.lockForLogin(email, AccountStatus.ACTIF)
                .filter(user -> user.getEmailVerifiedAt() != null)
                // Le super administrateur est initialisé par la configuration du serveur.
                .filter(user -> Hibernate.getClass(user) != SuperAdministrateur.class)
                .ifPresent(user -> {
                    var entry = resets.lockByUserId(user.getId()).orElseGet(() -> {
                        var created = new PasswordReset();
                        created.setUser(user);
                        return created;
                    });
                    if (entry.getLastRequestedAt() != null && now.isBefore(entry.getLastRequestedAt().plus(RESEND_DELAY))) {
                        return;
                    }
                    String token = secrets.token();
                    entry.setTokenHash(secrets.hash(token));
                    entry.setExpiresAt(now.plus(LINK_LIFETIME));
                    entry.setEncryptedMailToken(secrets.encrypt(token, "reset:" + user.getId()));
                    entry.setNextMailAttemptAt(now);
                    entry.setLastRequestedAt(now);
                    resets.save(entry);
                });
    }

    /** Remplace le mot de passe ; le lien ne sert qu'une fois. */
    @Transactional
    public void complete(String token, String newPassword) {
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new RequeteInvalideException("Le mot de passe dépasse 72 octets UTF-8.");
        }
        var entry = resets.findByTokenHash(secrets.hash(token))
                .orElseThrow(() -> new RequeteInvalideException(INVALID_LINK));
        var user = entry.getUser();
        if (entry.getExpiresAt() == null || !clock.instant().isBefore(entry.getExpiresAt())
                || user.getStatus() != AccountStatus.ACTIF) {
            throw new RequeteInvalideException(INVALID_LINK);
        }
        user.setPasswordHash(passwords.encode(newPassword));
        user.setFailedLogins(0);
        user.setLoginLockedUntil(null);
        rateLimiter.reinitialiser(user.getEmail());
        resets.delete(entry);
    }
}
