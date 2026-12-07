package ma.ensa.smartcampus.service;

import java.time.Clock;
import java.time.Instant;
import ma.ensa.smartcampus.repository.PasswordResetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Envoie le lien de réinitialisation puis efface sa copie chiffrée (même schéma que l'inscription). */
@Service
public class PasswordResetMailService {
    private static final Logger LOG = LoggerFactory.getLogger(PasswordResetMailService.class);
    private final PasswordResetRepository resets;
    private final EnrollmentSecrets secrets;
    private final JavaMailSender mail;
    private final Clock clock;
    private final String from;
    private final String resetPage;

    public PasswordResetMailService(PasswordResetRepository resets, EnrollmentSecrets secrets, JavaMailSender mail,
            Clock clock, @Value("${app.registration.from}") String from,
            @Value("${app.registration.public-url}") String baseUrl) {
        this.resets = resets;
        this.secrets = secrets;
        this.mail = mail;
        this.clock = clock;
        this.from = from;
        this.resetPage = baseUrl.replaceAll("/+$", "") + "/mot-de-passe#";
    }

    @Transactional
    public void deliver(long userId) {
        var entry = resets.lockByUserId(userId).orElse(null);
        if (entry == null) return;
        Instant now = clock.instant();
        if (entry.getNextMailAttemptAt() == null || now.isBefore(entry.getNextMailAttemptAt())) {
            return;
        }
        if (entry.getExpiresAt() != null && now.isBefore(entry.getExpiresAt()) && entry.getEncryptedMailToken() != null) {
            String token = secrets.decrypt(entry.getEncryptedMailToken(), "reset:" + userId);
            var message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(entry.getUser().getEmail());
            message.setSubject("SmartCampus – réinitialisation de votre mot de passe");
            message.setText("Pour choisir un nouveau mot de passe, ouvrez ce lien dans les 30 minutes :\n\n"
                    + resetPage + token
                    + "\n\nCe lien ne fonctionne qu’une fois. Si vous n’avez rien demandé, ignorez ce message : "
                    + "votre mot de passe actuel reste valable.");
            try {
                mail.send(message);
            } catch (MailException ex) {
                entry.setNextMailAttemptAt(now.plusSeconds(60));
                LOG.warn("Envoi du lien de réinitialisation différé pour le compte {} ({})", userId,
                        ex.getClass().getSimpleName());
                return;
            }
        }
        entry.setEncryptedMailToken(null);
        entry.setNextMailAttemptAt(null);
    }
}
