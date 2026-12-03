package ma.ensa.smartcampus.service;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.smartcampus.model.Reservation;
import ma.ensa.smartcampus.model.ReservationEvent;
import ma.ensa.smartcampus.model.ReservationMail;
import ma.ensa.smartcampus.repository.ReservationMailRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationMailService {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private final ReservationMailRepository messages;
    private final JavaMailSender smtp;
    private final Clock clock;
    @Value("${app.registration.from}") private String from;
    @Value("${app.registration.public-url}") private String baseUrl;

    void enqueue(Reservation booking, ReservationEvent event) {
        var room = booking.getRoom();
        String location = room.getNom() + (room.getBatiment() == null ? "" : ", bâtiment " + room.getBatiment());
        String period = booking.getDebut().format(DATE) + " de " + booking.getDebut().format(TIME)
                + " à " + booking.getFin().format(TIME) + " (heure du campus)";
        var message = new ReservationMail();
        message.setReservation(booking);
        message.setEvenement(event);
        message.setDestinataire(booking.getTitulaire().getEmail());
        String body = "Votre réservation pour " + location + " le " + period;
        message.setCorps(switch (event) {
            case CONFIRMATION -> body + " est confirmée.";
            case MODIFICATION -> "Votre modification est confirmée. Nouveau créneau : " + location + " le " + period + ".";
            case ANNULATION -> body + " a été annulée à votre demande.";
            case PRIORITE -> body + " a été annulée à la suite d’une réservation prioritaire d’un enseignant.\n\n"
                    + "Pour choisir un autre créneau, consultez le catalogue " + baseUrl.replaceAll("/+$", "") + "/salles";
        });
        message.setProchainEssai(clock.instant());
        messages.save(message);
    }

    @Transactional
    public void deliver(long id) {
        var message = messages.lockForDelivery(id).orElseThrow();
        var now = clock.instant();
        if (message.getProchainEssai() == null || message.getProchainEssai().isAfter(now)) return;
        var email = new SimpleMailMessage();
        email.setFrom(from);
        email.setTo(message.getDestinataire());
        email.setSubject(switch (message.getEvenement()) {
            case CONFIRMATION -> "SmartCampus – réservation confirmée";
            case MODIFICATION -> "SmartCampus – réservation modifiée";
            case ANNULATION, PRIORITE -> "SmartCampus – réservation annulée";
        });
        email.setText(message.getCorps());
        try {
            smtp.send(email);
        } catch (MailException ex) {
            message.setProchainEssai(now.plusSeconds(60));
            log.warn("Courriel de réservation {} différé ({})", id, ex.getClass().getSimpleName());
            return;
        }
        message.setProchainEssai(null);
    }
}
