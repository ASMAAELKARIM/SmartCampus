package ma.ensa.smartcampus.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import ma.ensa.smartcampus.dto.SeriesOccurrence;
import ma.ensa.smartcampus.model.StatutReservation;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.smartcampus.model.Reservation;
import ma.ensa.smartcampus.model.ReservationEvent;
import ma.ensa.smartcampus.model.ReservationMail;
import ma.ensa.smartcampus.model.Room;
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
        enqueue(booking, event, List.of());
    }

    void enqueue(Reservation booking, ReservationEvent event, List<Room> alternatives) {
        var room = booking.getRoom();
        String location = place(room);
        String period = booking.getDebut().format(DATE) + " de " + booking.getDebut().format(TIME)
                + " à " + booking.getFin().format(TIME) + " (heure du campus)";
        String catalogue = "Pour choisir un autre créneau, consultez le catalogue " + baseUrl.replaceAll("/+$", "") + "/salles";
        String reason = booking.getMotif() == null ? "" : "\n\nMotif : " + booking.getMotif();
        String body = "Votre réservation pour " + location + " le " + period;
        save(booking, event, switch (event) {
            case CONFIRMATION -> body + " est confirmée.";
            case MODIFICATION -> "Votre modification est confirmée. Nouveau créneau : " + location + " le " + period + ".";
            case ANNULATION -> body + " a été annulée à votre demande.";
            case PRIORITE -> body + " a été annulée à la suite d’une réservation prioritaire d’un enseignant.\n\n"
                    + suggestions(alternatives) + catalogue;
            case DEMANDE -> "Votre demande de réservation pour " + location + " le " + period
                    + " est en attente de validation par un administrateur." + reason;
            case APPROBATION -> body + " a été approuvée par un administrateur.";
            case REFUS -> "Votre demande de réservation pour " + location + " le " + period + " a été refusée."
                    + reason + "\n\n" + catalogue;
            case ANNULATION_ADMIN -> body + " a été annulée par un administrateur." + reason;
            case LIBERATION -> body + " a été libérée : votre présence n’a pas été confirmée à temps." + reason;
            case INDISPONIBILITE -> body + " a été annulée : la salle est indisponible à la suite d’un incident." + reason
                    + "\n\n" + suggestions(alternatives) + catalogue;
            case SERIE, SERIE_ANNULATION -> throw new IllegalArgumentException("Utiliser enqueueSeries.");
        });
    }

    /** Un seul courriel récapitulatif pour une série, rattaché à sa première réservation. */
    void enqueueSeries(List<Reservation> booked, List<SeriesOccurrence> skipped) {
        var first = booked.get(0);
        var text = new StringBuilder("Votre série de réservations pour ").append(place(first.getRoom()))
                .append(" est enregistrée (heure du campus) :\n");
        for (var booking : booked) {
            text.append("\n- ").append(slot(booking.getDebut(), booking.getFin())).append(" : ")
                    .append(booking.getStatut() == StatutReservation.EN_ATTENTE
                            ? "en attente de validation par un administrateur" : "confirmée");
        }
        if (!skipped.isEmpty()) {
            text.append("\n\nDates non réservées :");
            for (var date : skipped) {
                text.append("\n- ").append(slot(date.debut(), date.fin())).append(" : ").append(date.motif());
            }
        }
        text.append("\n\nVous pouvez modifier ou annuler chaque date, ou toute la série, depuis « Mes réservations ».");
        save(first, ReservationEvent.SERIE, text.toString());
    }

    void enqueueSeriesCancellation(List<Reservation> cancelled) {
        var text = new StringBuilder("Les dates suivantes de votre série pour ").append(place(cancelled.get(0).getRoom()))
                .append(" ont été annulées à votre demande :\n");
        for (var booking : cancelled) {
            text.append("\n- ").append(slot(booking.getDebut(), booking.getFin()));
        }
        save(cancelled.get(0), ReservationEvent.SERIE_ANNULATION, text.toString());
    }

    private void save(Reservation booking, ReservationEvent event, String body) {
        var message = new ReservationMail();
        message.setReservation(booking);
        message.setEvenement(event);
        message.setDestinataire(booking.getTitulaire().getEmail());
        message.setCorps(body);
        message.setProchainEssai(clock.instant());
        messages.save(message);
    }

    private static String slot(LocalDateTime debut, LocalDateTime fin) {
        return debut.format(DATE) + " de " + debut.format(TIME) + " à " + fin.format(TIME);
    }

    private static String place(Room room) {
        return room.getNom() + (room.getBatiment() == null ? "" : ", bâtiment " + room.getBatiment());
    }

    private static String suggestions(List<Room> alternatives) {
        if (alternatives.isEmpty()) return "";
        return "Salles libres sur le même créneau :\n" + alternatives.stream()
                .map(r -> "- " + place(r) + " (" + r.getCapacite() + " places)")
                .collect(Collectors.joining("\n")) + "\n\n";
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
            case ANNULATION, PRIORITE, ANNULATION_ADMIN, INDISPONIBILITE -> "SmartCampus – réservation annulée";
            case DEMANDE -> "SmartCampus – demande de réservation en attente";
            case APPROBATION -> "SmartCampus – réservation approuvée";
            case REFUS -> "SmartCampus – demande de réservation refusée";
            case LIBERATION -> "SmartCampus – réservation libérée";
            case SERIE -> "SmartCampus – série de réservations enregistrée";
            case SERIE_ANNULATION -> "SmartCampus – série de réservations annulée";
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
