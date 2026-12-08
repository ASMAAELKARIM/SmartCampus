package ma.ensa.smartcampus.service;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.smartcampus.model.ObjetEvent;
import ma.ensa.smartcampus.model.ObjetMail;
import ma.ensa.smartcampus.model.ObjetPerdu;
import ma.ensa.smartcampus.repository.ObjetMailRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Courriels du module LOST : mis en file, puis envoyés avec nouvelle tentative (comme MAINT et BOOK). */
@Service
@RequiredArgsConstructor
@Slf4j
public class ObjetMailService {
    private final ObjetMailRepository messages;
    private final JavaMailSender smtp;
    private final Clock clock;
    @Value("${app.registration.from}") private String from;
    @Value("${app.registration.public-url}") private String baseUrl;

    void enqueue(ObjetPerdu objet, ObjetEvent event, String recipient, String reason) {
        String what = "« " + objet.getTitre() + " » (" + objet.getReference() + ")";
        String site = baseUrl.replaceAll("/+$", "") + "/objets";
        String why = reason == null ? "" : "\n\nMotif : " + reason;
        var message = new ObjetMail();
        message.setObjet(objet);
        message.setEvenement(event);
        message.setDestinataire(recipient);
        message.setCorps(switch (event) {
            case DEMANDE -> "Votre demande de restitution pour " + what + " est enregistrée. Un administrateur "
                    + "va comparer votre description à l'objet et vous répondra par e-mail.\n\nSuivi : " + site;
            case ACCEPTATION -> "Votre demande pour " + what + " est acceptée. Présentez-vous au bureau de "
                    + "l'administration avec votre carte d'étudiant ou professionnelle et la référence "
                    + objet.getReference() + " pour récupérer l'objet.";
            case REFUS -> "Votre demande de restitution pour " + what + " n'a pas été retenue." + why;
            case RESTITUTION -> "L'objet " + what + " vous a été remis. Merci d'avoir utilisé SmartCampus.";
            case REMERCIEMENT -> "L'objet " + what + " que vous avez trouvé a été rendu à son propriétaire. Merci !";
            case SIGNALE_TROUVE -> "Un membre du campus indique avoir trouvé votre objet " + what + ". Il doit le "
                    + "déposer au bureau de l'administration. Consultez les objets trouvés et faites une demande de "
                    + "restitution, ou présentez-vous au bureau.\n\n" + site;
            case CLOTURE -> "Votre annonce " + what + " est clôturée." + why;
        });
        message.setProchainEssai(clock.instant());
        messages.save(message);
    }

    @Transactional
    public void deliver(long id) {
        var message = messages.lockForDelivery(id).orElseThrow();
        var now = clock.instant();
        if (message.getProchainEssai() == null || message.getProchainEssai().isAfter(now)) return;
        var ref = message.getObjet().getReference();
        var email = new SimpleMailMessage();
        email.setFrom(from);
        email.setTo(message.getDestinataire());
        email.setSubject(switch (message.getEvenement()) {
            case DEMANDE -> "SmartCampus – demande de restitution " + ref + " enregistrée";
            case ACCEPTATION -> "SmartCampus – objet " + ref + " à récupérer";
            case REFUS -> "SmartCampus – demande de restitution " + ref + " refusée";
            case RESTITUTION -> "SmartCampus – objet " + ref + " restitué";
            case REMERCIEMENT -> "SmartCampus – objet " + ref + " rendu à son propriétaire";
            case SIGNALE_TROUVE -> "SmartCampus – votre objet " + ref + " a peut-être été trouvé";
            case CLOTURE -> "SmartCampus – annonce " + ref + " clôturée";
        });
        email.setText(message.getCorps());
        try {
            smtp.send(email);
        } catch (MailException ex) {
            message.setProchainEssai(now.plusSeconds(60));
            log.warn("Courriel d'objet {} différé ({})", id, ex.getClass().getSimpleName());
            return;
        }
        message.setProchainEssai(null);
    }
}
