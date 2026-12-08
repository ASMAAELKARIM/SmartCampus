package ma.ensa.smartcampus.service;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.smartcampus.model.Incident;
import ma.ensa.smartcampus.model.IncidentEvent;
import ma.ensa.smartcampus.model.IncidentMail;
import ma.ensa.smartcampus.repository.IncidentMailRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Courriels du module MAINT, mis en file puis envoyés avec nouvelle tentative (comme les réservations). */
@Service
@RequiredArgsConstructor
@Slf4j
public class IncidentMailService {
    private final IncidentMailRepository messages;
    private final JavaMailSender smtp;
    private final Clock clock;
    @Value("${app.registration.from}") private String from;
    @Value("${app.registration.public-url}") private String baseUrl;

    void enqueue(Incident incident, IncidentEvent event, String recipient) {
        var room = incident.getRoom();
        String where = room.getNom() + (room.getBatiment() == null ? "" : ", bâtiment " + room.getBatiment());
        String ref = incident.getReference();
        String site = baseUrl.replaceAll("/+$", "");
        String reason = incident.getMotif() == null ? "" : "\n\nMotif : " + incident.getMotif();
        var message = new IncidentMail();
        message.setIncident(incident);
        message.setEvenement(event);
        message.setDestinataire(recipient);
        message.setCorps(switch (event) {
            case SIGNALEMENT -> "Votre signalement " + ref + " pour " + where + " est enregistré. "
                    + "Un administrateur va le prendre en charge.\n\nSuivez son avancement : " + site + "/signalements";
            case ASSIGNATION -> "L'intervention " + ref + " (" + where + ") vous est confiée.\n\n"
                    + incident.getDescription() + "\n\nVos interventions : " + site + "/interventions";
            case PRISE_EN_CHARGE -> "Votre signalement " + ref + " pour " + where + " est pris en charge par un technicien.";
            case RESOLUTION -> "Votre signalement " + ref + " pour " + where + " est résolu." + reason;
            case REJET -> "Votre signalement " + ref + " pour " + where + " a été clôturé sans intervention." + reason;
        });
        message.setProchainEssai(clock.instant());
        messages.save(message);
    }

    @Transactional
    public void deliver(long id) {
        var message = messages.lockForDelivery(id).orElseThrow();
        var now = clock.instant();
        if (message.getProchainEssai() == null || message.getProchainEssai().isAfter(now)) return;
        var ref = message.getIncident().getReference();
        var email = new SimpleMailMessage();
        email.setFrom(from);
        email.setTo(message.getDestinataire());
        email.setSubject(switch (message.getEvenement()) {
            case SIGNALEMENT -> "SmartCampus – signalement " + ref + " enregistré";
            case ASSIGNATION -> "SmartCampus – intervention " + ref + " à traiter";
            case PRISE_EN_CHARGE -> "SmartCampus – signalement " + ref + " pris en charge";
            case RESOLUTION -> "SmartCampus – signalement " + ref + " résolu";
            case REJET -> "SmartCampus – signalement " + ref + " clôturé";
        });
        email.setText(message.getCorps());
        try {
            smtp.send(email);
        } catch (MailException ex) {
            message.setProchainEssai(now.plusSeconds(60));
            log.warn("Courriel d'incident {} différé ({})", id, ex.getClass().getSimpleName());
            return;
        }
        message.setProchainEssai(null);
    }
}
