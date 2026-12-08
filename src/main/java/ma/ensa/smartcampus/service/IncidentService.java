package ma.ensa.smartcampus.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import ma.ensa.smartcampus.dto.RoomAlert;
import ma.ensa.smartcampus.dto.RoomDetails;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.AdminReservationDetails;
import ma.ensa.smartcampus.dto.IncidentAssignment;
import ma.ensa.smartcampus.model.RoomBlock;
import ma.ensa.smartcampus.repository.RoomBlockRepository;
import ma.ensa.smartcampus.dto.IncidentDetails;
import ma.ensa.smartcampus.entity.Administrateur;
import ma.ensa.smartcampus.entity.SuperAdministrateur;
import ma.ensa.smartcampus.entity.Technicien;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.model.PrioriteIncident;
import org.hibernate.Hibernate;
import ma.ensa.smartcampus.dto.IncidentHistoryEntry;
import ma.ensa.smartcampus.dto.IncidentReport;
import ma.ensa.smartcampus.dto.IncidentRequest;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import ma.ensa.smartcampus.exception.RessourceIntrouvableException;
import ma.ensa.smartcampus.model.Incident;
import ma.ensa.smartcampus.model.IncidentAction;
import ma.ensa.smartcampus.model.IncidentEvent;
import ma.ensa.smartcampus.model.StatutIncident;
import ma.ensa.smartcampus.repository.IncidentActionRepository;
import ma.ensa.smartcampus.repository.IncidentRepository;
import ma.ensa.smartcampus.repository.RoomRepository;
import ma.ensa.smartcampus.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Module MAINT : signalement et suivi des incidents des salles. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IncidentService {
    private final IncidentRepository incidents;
    private final IncidentActionRepository actions;
    private final RoomRepository rooms;
    private final UserRepository users;
    private final IncidentMailService mail;
    private final RoomBlockRepository blocks;
    private final ReservationService reservations;
    private final BookingPolicy policy;
    private final Clock clock;

    // ---------------------------------------------------------------- SC-41 : signalement

    /** Crée le signalement, ou renvoie l'incident déjà ouvert pour le même problème (anti-doublon). */
    @Transactional
    public IncidentReport report(IncidentRequest request, String email) {
        var declarant = activeUser(email);
        // Le verrou sur la salle sérialise deux signalements simultanés du même problème.
        var room = rooms.lockForScheduling(request.salleId())
                .orElseThrow(() -> new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE));
        if (request.equipement() != null && !room.getEquipements().contains(request.equipement())) {
            throw new RequeteInvalideException("Cet équipement n’est pas recensé dans cette salle.");
        }
        var existing = request.equipement() == null
                ? incidents.findFirstByRoomIdAndTypeAndEquipementIsNullAndStatutInOrderById(room.getId(), request.type(),
                        StatutIncident.OUVERTS)
                : incidents.findFirstByRoomIdAndTypeAndEquipementAndStatutInOrderById(room.getId(), request.type(),
                        request.equipement(), StatutIncident.OUVERTS);
        if (existing.isPresent()) {
            return new IncidentReport(details(existing.get()), true);
        }
        var incident = new Incident();
        incident.setReference(nextReference());
        incident.setRoom(room);
        incident.setDeclarant(declarant);
        incident.setType(request.type());
        incident.setEquipement(request.equipement());
        incident.setPriorite(request.priorite());
        incident.setDescription(request.description().strip());
        incident.setStatut(StatutIncident.SIGNALE);
        incident.setDateDeclaration(clock.instant());
        incidents.save(incident);
        record(incident, "Signalement créé.", email);
        mail.enqueue(incident, IncidentEvent.SIGNALEMENT, declarant.getEmail());
        return new IncidentReport(details(incident), false);
    }

    /** « Mes signalements » : du plus récent au plus ancien. */
    public List<IncidentDetails> mine(String email) {
        return incidents.findByDeclarantEmailOrderByDateDeclarationDesc(email).stream().map(this::details).toList();
    }

    /** Historique visible par le déclarant de l'incident. */
    public List<IncidentHistoryEntry> history(long id, String email) {
        var incident = incidents.findWithPeopleById(id)
                .filter(i -> i.getDeclarant().getEmail().equals(email))
                .orElseThrow(() -> new RessourceIntrouvableException("Signalement introuvable."));
        return historyOf(incident);
    }

    // ---------------------------------------------------------------- SC-42 : administration

    /** Incidents triés par urgence : critiques d'abord, puis les plus anciens. Sans filtre : les incidents ouverts. */
    public List<IncidentDetails> adminList(StatutIncident statut) {
        var statuts = statut == null ? StatutIncident.OUVERTS : java.util.Set.of(statut);
        return incidents.findByStatutIn(statuts).stream().sorted(BY_URGENCY).map(this::details).toList();
    }

    public List<IncidentHistoryEntry> adminHistory(long id) {
        return historyOf(incidents.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Incident introuvable.")));
    }

    /** Confirme la priorité et assigne (ou réassigne) un technicien actif. */
    @Transactional
    public IncidentDetails assign(long id, IncidentAssignment assignment, String actor) {
        var incident = lockedOpen(id);
        var technician = users.findById(assignment.technicienId())
                .filter(u -> Hibernate.getClass(u) == Technicien.class && u.getStatus() == AccountStatus.ACTIF)
                .orElseThrow(() -> new RequeteInvalideException("Ce technicien n’existe pas ou n’est pas actif."));
        incident.setPriorite(assignment.priorite());
        incident.setTechnicien(technician);
        record(incident, "Assigné à " + fullName(technician) + ", priorité " + label(assignment.priorite()) + ".", actor);
        mail.enqueue(incident, IncidentEvent.ASSIGNATION, technician.getEmail());
        return details(incident);
    }

    /** Clôt un signalement sans intervention (doublon, faux problème), avec un motif obligatoire. */
    @Transactional
    public IncidentDetails reject(long id, String motif, String actor) {
        var incident = lockedOpen(id);
        incident.setStatut(StatutIncident.REJETE);
        incident.setMotif(motif.strip());
        incident.setDateResolution(clock.instant());
        record(incident, incident.getMotif(), actor);
        mail.enqueue(incident, IncidentEvent.REJET, incident.getDeclarant().getEmail());
        return details(incident);
    }

    // ---------------------------------------------------------------- SC-43 : blocage de la salle

    /** Réservations qu'un blocage annulerait : l'administrateur les voit avant de confirmer. */
    public List<AdminReservationDetails> blockPreview(long id) {
        var incident = incidents.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Incident introuvable."));
        if (!incident.getStatut().ouvert()) throw new ConflitException("Cet incident est déjà clôturé.");
        return reservations.affectedByUnavailability(incident.getRoom().getId());
    }

    /**
     * Bloque la salle dès maintenant et « jusqu'à réparation », puis annule explicitement chaque réservation
     * touchée avec un e-mail au titulaire : aucune annulation silencieuse.
     */
    @Transactional
    public IncidentDetails blockRoom(long id, String actor) {
        var incident = lockedOpen(id);
        if (blocks.existsByIncidentIdAndLeveLeIsNull(id)) {
            throw new ConflitException("La salle est déjà bloquée pour cet incident.");
        }
        var room = rooms.lockForScheduling(incident.getRoom().getId())
                .orElseThrow(() -> new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE));
        var now = policy.now();
        var block = new RoomBlock();
        block.setRoom(room);
        block.setDebut(now);
        block.setFin(null);
        String motif = "Incident " + incident.getReference() + " : " + incident.getDescription();
        block.setMotif(motif.length() > 300 ? motif.substring(0, 297) + "…" : motif);
        block.setCreePar(actor);
        block.setCreeLe(now);
        block.setIncident(incident);
        blocks.save(block);
        int cancelled = reservations.cancelForUnavailability(room.getId(),
                "Salle indisponible à la suite de l’incident " + incident.getReference() + ".", actor);
        record(incident, "Salle bloquée jusqu’à réparation ; " + cancelled
                + (cancelled > 1 ? " réservations annulées" : " réservation annulée") + " avec e-mail aux titulaires.", actor);
        return details(incident);
    }

    /** Réouverture validée par un administrateur : la salle redevient réservable. */
    @Transactional
    public IncidentDetails reopenRoom(long id, String actor) {
        var incident = incidents.lockById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Incident introuvable."));
        var block = blocks.findFirstByIncidentIdAndLeveLeIsNull(id)
                .orElseThrow(() -> new ConflitException("La salle n’est pas bloquée pour cet incident."));
        rooms.lockForScheduling(block.getRoom().getId());
        block.setLeveLe(policy.now());
        block.setLevePar(actor);
        record(incident, "Salle rouverte.", actor);
        return details(incident);
    }

    // ---------------------------------------------------------------- SC-51 : technicien

    /** « Mes interventions » : les ouvertes par urgence, puis les terminées, des plus récentes aux plus anciennes. */
    public List<IncidentDetails> assignedTo(String email) {
        var mine = incidents.findByTechnicienEmail(email);
        var open = mine.stream().filter(i -> i.getStatut().ouvert()).sorted(BY_URGENCY);
        var closed = mine.stream().filter(i -> !i.getStatut().ouvert())
                .sorted(java.util.Comparator.comparing(Incident::getDateResolution,
                        java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        return java.util.stream.Stream.concat(open, closed).map(this::details).toList();
    }

    public List<IncidentHistoryEntry> technicianHistory(long id, String email) {
        return historyOf(incidents.findWithPeopleById(id).filter(i -> assignedTo(i, email))
                .orElseThrow(() -> new RessourceIntrouvableException("Intervention introuvable.")));
    }

    /** SIGNALE → EN_COURS : le technicien assigné (ou un administrateur) commence l'intervention. */
    @Transactional
    public IncidentDetails start(long id, String actor) {
        var incident = lockedOpen(id);
        requireAllowed(incident, actor);
        if (incident.getStatut() != StatutIncident.SIGNALE) {
            throw new ConflitException("Cette intervention est déjà en cours.");
        }
        incident.setStatut(StatutIncident.EN_COURS);
        incident.setDateEnCours(clock.instant());
        record(incident, "Intervention commencée.", actor);
        mail.enqueue(incident, IncidentEvent.PRISE_EN_CHARGE, incident.getDeclarant().getEmail());
        return details(incident);
    }

    /** EN_COURS → RESOLU, avec une note obligatoire décrivant l'intervention. */
    @Transactional
    public IncidentDetails resolve(long id, String note, String actor) {
        var incident = lockedOpen(id);
        requireAllowed(incident, actor);
        if (incident.getStatut() != StatutIncident.EN_COURS) {
            throw new ConflitException("Commencez l’intervention avant de la déclarer résolue.");
        }
        incident.setStatut(StatutIncident.RESOLU);
        incident.setMotif(note.strip());
        incident.setDateResolution(clock.instant());
        record(incident, incident.getMotif(), actor);
        mail.enqueue(incident, IncidentEvent.RESOLUTION, incident.getDeclarant().getEmail());
        return details(incident);
    }

    // ---------------------------------------------------------------- outils

    private static final java.util.Comparator<Incident> BY_URGENCY = java.util.Comparator
            .comparing(Incident::getPriorite, java.util.Comparator.reverseOrder())
            .thenComparing(Incident::getDateDeclaration);

    private Incident lockedOpen(long id) {
        var incident = incidents.lockById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Incident introuvable."));
        if (!incident.getStatut().ouvert()) throw new ConflitException("Cet incident est déjà clôturé.");
        return incident;
    }

    /** Seul le technicien assigné, ou un administrateur, fait avancer l'intervention. */
    private void requireAllowed(Incident incident, String actor) {
        var user = activeUser(actor);
        var type = Hibernate.getClass(user);
        if (type == Administrateur.class || type == SuperAdministrateur.class) {
            if (incident.getTechnicien() == null) {
                throw new ConflitException("Assignez d’abord un technicien à cet incident.");
            }
            return;
        }
        if (!assignedTo(incident, actor)) throw new AccessDeniedException("Cette intervention ne vous est pas assignée.");
    }

    private static boolean assignedTo(Incident incident, String email) {
        return incident.getTechnicien() != null && incident.getTechnicien().getEmail().equals(email);
    }

    private static String fullName(Utilisateur user) {
        return (user.getFirstName() + " " + user.getLastName()).strip();
    }

    private static String label(PrioriteIncident priorite) {
        return switch (priorite) {
            case FAIBLE -> "faible";
            case MOYEN -> "moyenne";
            case ELEVE -> "élevée";
            case CRITIQUE -> "critique";
        };
    }

    List<IncidentHistoryEntry> historyOf(Incident incident) {
        return actions.findByIncidentIdOrderById(incident.getId()).stream()
                .map(a -> new IncidentHistoryEntry(a.getStatut(), a.getNote(), a.getAuteur(), a.getDateAction()))
                .toList();
    }

    void record(Incident incident, String note, String author) {
        actions.save(new IncidentAction(incident, note, author, clock.instant()));
    }

    private String nextReference() {
        int year = LocalDate.ofInstant(clock.instant(), RoomPeriods.CAMPUS).getYear();
        return "INC-" + year + "-" + String.format("%04d", incidents.nextReferenceNumber());
    }

    private Utilisateur activeUser(String email) {
        return users.findByEmailAndStatus(email, AccountStatus.ACTIF)
                .orElseThrow(() -> new AccessDeniedException("Compte inactif."));
    }

    IncidentDetails details(Incident i) {
        var room = i.getRoom();
        return new IncidentDetails(i.getId(), i.getReference(), room.getId(), room.getNom(), room.getBatiment(),
                i.getType(), i.getEquipement(), i.getPriorite(), i.getDescription(), i.getStatut(), i.getMotif(),
                i.getDateDeclaration(), i.getDateEnCours(), i.getDateResolution(), i.getDeclarant().getEmail(),
                i.getTechnicien() == null ? null : i.getTechnicien().getEmail(),
                blocks.existsByIncidentIdAndLeveLeIsNull(i.getId()));
    }

    /** SC-52 : ajoute aux fiches de salles leurs incidents ouverts (disparaissent une fois résolus ou rejetés). */
    @Transactional(readOnly = true)
    public List<RoomDetails> withOpenIncidents(List<RoomDetails> roomList) {
        if (roomList.isEmpty()) {
            return roomList;
        }
        var byRoom = incidents.findByRoomIdInAndStatutInOrderById(roomList.stream().map(RoomDetails::id).toList(),
                StatutIncident.OUVERTS).stream().collect(Collectors.groupingBy(i -> i.getRoom().getId(),
                Collectors.mapping(i -> new RoomAlert(i.getReference(), i.getType(), i.getEquipement(), i.getStatut()),
                        Collectors.toList())));
        return roomList.stream().map(r -> r.withIncidents(byRoom.getOrDefault(r.id(), List.of()))).toList();
    }
}
