package ma.ensa.smartcampus.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.AdminReservationDetails;
import ma.ensa.smartcampus.dto.BookingQuota;
import ma.ensa.smartcampus.dto.ReservationDetails;
import ma.ensa.smartcampus.dto.ReservationHistoryEntry;
import ma.ensa.smartcampus.dto.ReservationRequest;
import ma.ensa.smartcampus.dto.RoomFilter;
import ma.ensa.smartcampus.dto.SeriesOccurrence;
import ma.ensa.smartcampus.dto.SeriesRequest;
import ma.ensa.smartcampus.dto.SeriesResult;
import ma.ensa.smartcampus.entity.*;
import ma.ensa.smartcampus.exception.*;
import ma.ensa.smartcampus.model.Reservation;
import ma.ensa.smartcampus.model.ReservationEvent;
import ma.ensa.smartcampus.model.ReservationHistorique;
import ma.ensa.smartcampus.model.ReservationSerie;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.StatutReservation;
import ma.ensa.smartcampus.repository.*;
import ma.ensa.smartcampus.repository.specification.RoomSpecifications;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réservations de salles. Les demandes ordinaires sont confirmées automatiquement ;
 * seuls les cas exceptionnels (salle sensible, quota étudiant dépassé) attendent un administrateur.
 * Toutes les règles passent par {@link #plan} : réservation simple, modification et chaque date d'une série.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReservationService {
    /** Auteur des changements faits automatiquement. */
    public static final String SYSTEME = "SmartCampus";
    private static final String REMPLACEMENT = "Réservation prioritaire d’un enseignant.";
    /** Une série couvre au plus un semestre. */
    static final int SERIES_MAX_WEEKS = 26;

    private final RoomRepository rooms;
    private final RoomBlockRepository blocks;
    private final UserRepository users;
    private final ReservationRepository reservations;
    private final ReservationSerieRepository series;
    private final ReservationHistoriqueRepository history;
    private final ReservationMailService mail;
    private final BookingPolicy policy;
    private final Clock clock;

    /** Décision prise par les règles pour un créneau, sans rien modifier. */
    private record Plan(String waitReason, List<Reservation> replaced) {}

    // ---------------------------------------------------------------- titulaire

    @Transactional
    public ReservationDetails create(ReservationRequest request, String email) {
        RoomPeriods.requireBookable(request.debut(), request.fin());
        var room = lockRoom(request.salleId());
        var actor = actor(email, true);
        var plan = plan(room, actor, request.debut(), request.fin(), -1L);
        return details(apply(new Reservation(), room, actor, request.debut(), request.fin(), plan, email, null, true));
    }

    @Transactional
    public ReservationDetails update(long id, ReservationRequest request, String email) {
        RoomPeriods.requireBookable(request.debut(), request.fin());
        long sourceId = ownedRoomId(id, email);
        long targetId = request.salleId();
        // Un ordre stable évite les interblocages lorsque deux réservations échangent de salle.
        var first = lockRoom(Math.min(sourceId, targetId));
        var last = sourceId == targetId ? first : lockRoom(Math.max(sourceId, targetId));
        var booking = ownedAfterLock(id, email, sourceId);
        requireActive(booking);
        requireUpcoming(booking);
        if (sourceId == targetId && booking.getDebut().equals(request.debut()) && booking.getFin().equals(request.fin())) {
            return details(booking);
        }
        var room = first.getId() == targetId ? first : last;
        var actor = actor(email, true);
        var plan = plan(room, actor, request.debut(), request.fin(), booking.getId());
        return details(apply(booking, room, actor, request.debut(), request.fin(), plan, email, booking.getSerie(), true));
    }

    @Transactional
    public void cancel(long id, String email) {
        long sourceId = ownedRoomId(id, email);
        lockRoom(sourceId);
        var booking = ownedAfterLock(id, email, sourceId);
        if (!booking.getStatut().actif()) return;
        requireUpcoming(booking);
        change(booking, StatutReservation.ANNULEE, "Annulée par le titulaire.", email);
        mail.enqueue(booking, ReservationEvent.ANNULATION);
    }

    /** Règle 4 : le titulaire confirme qu'il occupe bien la salle. */
    @Transactional
    public ReservationDetails checkIn(long id, String email) {
        long roomId = ownedRoomId(id, email);
        lockRoom(roomId);
        var booking = ownedAfterLock(id, email, roomId);
        if (booking.getStatut() != StatutReservation.CONFIRMEE) {
            throw new ConflitException("Seule une réservation confirmée peut être pointée.");
        }
        if (booking.getPresenceLe() == null) {
            if (!policy.checkInOpen(booking.getDebut())) {
                throw new ConflitException("La présence se confirme entre " + policy.checkInMinutes()
                        + " min avant et " + policy.checkInMinutes() + " min après le début.");
            }
            booking.setPresenceLe(policy.now());
        }
        return details(booking);
    }

    public List<ReservationDetails> timetable(String email) {
        return reservations.findByTitulaireEmailAndFinAfterOrderByDebut(email, policy.now())
                .stream().map(this::details).toList();
    }

    public ReservationDetails get(long id, String email) {
        return reservations.findByIdAndTitulaireEmail(id, email).map(this::details)
                .orElseThrow(() -> new RessourceIntrouvableException("Réservation introuvable."));
    }

    /** Règle 1 vue par l'utilisateur : heures de la semaine en cours et réservations actives à venir. */
    public BookingQuota quota(String email) {
        var actor = actor(email, false);
        boolean teacher = Hibernate.getClass(actor) == Enseignant.class;
        var now = policy.now();
        var weekStart = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
        long minutes = reservations.forUserBetween(actor.getId(), weekStart, weekStart.plusWeeks(1), -1L,
                StatutReservation.ACTIFS).stream()
                .mapToLong(r -> Duration.between(r.getDebut(), r.getFin()).toMinutes()).sum();
        long upcoming = reservations.countUpcoming(actor.getId(), now, -1L, StatutReservation.ACTIFS);
        return new BookingQuota(teacher ? UserRole.TEACHER : UserRole.STUDENT, minutes,
                teacher ? null : policy.studentWeeklyHours(), upcoming,
                teacher ? null : policy.studentMaxUpcoming(), policy.horizonDays(teacher));
    }

    public List<ReservationHistoryEntry> history(long id, String email) {
        ownedRoomId(id, email);
        return history.findByReservationIdOrderById(id).stream()
                .map(h -> new ReservationHistoryEntry(h.getStatut(), h.getMotif(), h.getAuteur(), h.getDateAction()))
                .toList();
    }

    // ---------------------------------------------------------------- séries (SC-34)

    /** Aperçu : chaque date passe par les mêmes règles qu'une réservation simple, sans rien enregistrer. */
    public List<SeriesOccurrence> previewSeries(SeriesRequest request, String email) {
        var dates = seriesDates(request);
        var actor = teacher(actor(email, false));
        var room = rooms.findById(request.salleId())
                .orElseThrow(() -> new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE));
        var result = new ArrayList<SeriesOccurrence>();
        for (var date : dates) {
            var debut = date.atTime(request.heureDebut());
            var fin = date.atTime(request.heureFin());
            try {
                var plan = plan(room, actor, debut, fin, -1L);
                result.add(plan.waitReason() != null
                        ? new SeriesOccurrence(debut, fin, SeriesOccurrence.Etat.VALIDATION, plan.waitReason())
                        : plan.replaced().isEmpty()
                        ? new SeriesOccurrence(debut, fin, SeriesOccurrence.Etat.LIBRE, null)
                        : new SeriesOccurrence(debut, fin, SeriesOccurrence.Etat.PRIORITAIRE,
                                replacedLabel(plan.replaced().size())));
            } catch (ConflitException | RequeteInvalideException refused) {
                result.add(new SeriesOccurrence(debut, fin, SeriesOccurrence.Etat.INDISPONIBLE, refused.getMessage()));
            }
        }
        return result;
    }

    /** Réserve toutes les dates encore possibles ; les autres sont ignorées et signalées. */
    @Transactional
    public SeriesResult createSeries(SeriesRequest request, String email) {
        var dates = seriesDates(request);
        var room = lockRoom(request.salleId());
        var actor = teacher(actor(email, true));
        var serie = new ReservationSerie();
        serie.setTitulaire(actor);
        serie.setRoom(room);
        serie.setDateDebut(request.dateDebut());
        serie.setDateFin(request.dateFin());
        serie.setHeureDebut(request.heureDebut());
        serie.setHeureFin(request.heureFin());
        serie.setIntervalleSemaines(request.intervalle());
        serie.setCreeLe(clock.instant());
        series.save(serie);
        var booked = new ArrayList<Reservation>();
        var skipped = new ArrayList<SeriesOccurrence>();
        for (var date : dates) {
            var debut = date.atTime(request.heureDebut());
            var fin = date.atTime(request.heureFin());
            Plan plan;
            try {
                plan = plan(room, actor, debut, fin, -1L);
            } catch (ConflitException | RequeteInvalideException refused) {
                skipped.add(new SeriesOccurrence(debut, fin, SeriesOccurrence.Etat.INDISPONIBLE, refused.getMessage()));
                continue;
            }
            booked.add(apply(new Reservation(), room, actor, debut, fin, plan, email, serie, false));
        }
        if (booked.isEmpty()) {
            // L'exception annule la transaction : la série vide n'est pas conservée.
            throw new ConflitException("Aucune date de la série n’est disponible.");
        }
        mail.enqueueSeries(booked, skipped);
        return new SeriesResult(serie.getId(), booked.stream().map(this::details).toList(), skipped);
    }

    /** Annule les dates à venir encore actives d'une série ; renvoie leur nombre. */
    @Transactional
    public int cancelSeries(long serieId, String email) {
        series.findByIdAndTitulaireEmail(serieId, email)
                .orElseThrow(() -> new RessourceIntrouvableException("Série introuvable."));
        // Une date peut avoir été déplacée dans une autre salle : on verrouille chaque salle, dans l'ordre.
        var roomIds = new TreeSet<Long>();
        reservations.findBySerieIdOrderByDebut(serieId).forEach(r -> roomIds.add(r.getRoom().getId()));
        roomIds.forEach(this::lockRoom);
        var now = policy.now();
        var cancelled = new ArrayList<Reservation>();
        for (var booking : reservations.findBySerieIdOrderByDebut(serieId)) {
            if (booking.getStatut().actif() && booking.getDebut().isAfter(now)) {
                change(booking, StatutReservation.ANNULEE, "Série annulée par le titulaire.", email);
                cancelled.add(booking);
            }
        }
        if (!cancelled.isEmpty()) mail.enqueueSeriesCancellation(cancelled);
        return cancelled.size();
    }

    private List<LocalDate> seriesDates(SeriesRequest request) {
        RoomPeriods.requireBookable(request.dateDebut().atTime(request.heureDebut()),
                request.dateDebut().atTime(request.heureFin()));
        if (request.dateFin().isBefore(request.dateDebut())) {
            throw new RequeteInvalideException("La date de fin doit suivre la première séance.");
        }
        if (request.dateFin().isAfter(request.dateDebut().plusWeeks(SERIES_MAX_WEEKS))) {
            throw new RequeteInvalideException("Une série couvre au plus " + SERIES_MAX_WEEKS + " semaines.");
        }
        var dates = new ArrayList<LocalDate>();
        for (var date = request.dateDebut(); !date.isAfter(request.dateFin()); date = date.plusWeeks(request.intervalle())) {
            dates.add(date);
        }
        return dates;
    }

    private static String replacedLabel(int count) {
        return count == 1 ? "Remplacera 1 réservation étudiante." : "Remplacera " + count + " réservations étudiantes.";
    }

    // ---------------------------------------------------------------- administration

    public List<AdminReservationDetails> adminList(StatutReservation statut) {
        var statuts = statut == null ? EnumSet.allOf(StatutReservation.class) : EnumSet.of(statut);
        return reservations.upcomingWithStatus(policy.now(), statuts).stream().map(this::adminDetails).toList();
    }

    @Transactional
    public AdminReservationDetails approve(long id, String actor) {
        var booking = lockedById(id);
        requirePending(booking, "approuvée");
        requireUpcoming(booking);
        change(booking, StatutReservation.CONFIRMEE, null, actor);
        mail.enqueue(booking, ReservationEvent.APPROBATION);
        return adminDetails(booking);
    }

    @Transactional
    public AdminReservationDetails refuse(long id, String motif, String actor) {
        var booking = lockedById(id);
        requirePending(booking, "refusée");
        change(booking, StatutReservation.REFUSEE, motif.strip(), actor);
        mail.enqueue(booking, ReservationEvent.REFUS);
        return adminDetails(booking);
    }

    @Transactional
    public AdminReservationDetails adminCancel(long id, String motif, String actor) {
        var booking = lockedById(id);
        requireActive(booking);
        if (!booking.getFin().isAfter(policy.now())) throw new ConflitException("Cette réservation est terminée.");
        change(booking, StatutReservation.ANNULEE, motif.strip(), actor);
        mail.enqueue(booking, ReservationEvent.ANNULATION_ADMIN);
        return adminDetails(booking);
    }

    // ---------------------------------------------------------------- indisponibilité d'une salle (SC-43)

    /** Réservations qu'un blocage commençant maintenant toucherait : affichées avant confirmation. */
    public List<AdminReservationDetails> affectedByUnavailability(long roomId) {
        return reservations.activeFrom(roomId, policy.now(), StatutReservation.ACTIFS).stream()
                .map(this::adminDetails).toList();
    }

    /**
     * Annule explicitement chaque réservation encore active de la salle, avec un e-mail au titulaire
     * (motif + salles libres équivalentes). Renvoie le nombre de réservations annulées.
     */
    @Transactional
    public int cancelForUnavailability(long roomId, String motif, String actor) {
        lockRoom(roomId);
        var affected = reservations.activeFrom(roomId, policy.now(), StatutReservation.ACTIFS);
        for (var booking : affected) {
            change(booking, StatutReservation.ANNULEE, motif, actor);
            mail.enqueue(booking, ReservationEvent.INDISPONIBILITE, alternatives(booking));
        }
        return affected.size();
    }

    // ---------------------------------------------------------------- traitements automatiques

    public List<Long> dueNoShows() {
        var now = policy.now();
        return reservations.noShows(policy.checkInDeadline(now), now);
    }

    public List<Long> dueExpiredRequests() {
        return reservations.expiredRequests(policy.now());
    }

    /** Règle 4 : libère une réservation dont la présence n'a pas été confirmée à temps. */
    @Transactional
    public void releaseIfAbsent(long id) {
        var booking = lockedById(id);
        var now = policy.now();
        if (booking.getStatut() != StatutReservation.CONFIRMEE || booking.getPresenceLe() != null
                || !booking.getDebut().isBefore(policy.checkInDeadline(now)) || !booking.getFin().isAfter(now)) {
            return;
        }
        change(booking, StatutReservation.LIBEREE, "Présence non confirmée dans les "
                + policy.checkInMinutes() + " minutes suivant le début.", SYSTEME);
        mail.enqueue(booking, ReservationEvent.LIBERATION);
    }

    /** Une demande non traitée avant le début du créneau est refusée automatiquement. */
    @Transactional
    public void expireIfUnanswered(long id) {
        var booking = lockedById(id);
        if (booking.getStatut() != StatutReservation.EN_ATTENTE || booking.getDebut().isAfter(policy.now())) return;
        change(booking, StatutReservation.REFUSEE, "Demande non traitée avant le début du créneau.", SYSTEME);
        mail.enqueue(booking, ReservationEvent.REFUS);
    }

    // ---------------------------------------------------------------- règles

    /**
     * Applique toutes les règles à un créneau sans rien modifier. Lève une exception si le créneau est refusé ;
     * sinon indique s'il doit attendre un administrateur et quelles réservations étudiantes il remplace.
     */
    private Plan plan(Room room, Utilisateur actor, LocalDateTime debut, LocalDateTime fin, long self) {
        boolean teacher = Hibernate.getClass(actor) == Enseignant.class;
        RoomPeriods.requireBookable(debut, fin);
        var now = policy.now();
        if (!debut.isAfter(now)) {
            throw new RequeteInvalideException("Le début du créneau doit être à venir.");
        }
        policy.requireWithinHorizon(teacher, debut);
        if (blocks.overlapsRoom(room, debut, fin)) {
            throw new ConflitException("Cette salle est bloquée sur ce créneau.");
        }
        var conflicts = reservations.conflicting(room.getId(), debut, fin).stream()
                .filter(other -> other.getId() != self).toList();
        // Règle 2 : seuls les cas exceptionnels attendent un administrateur.
        String waitReason = room.isValidationRequise() ? "Salle soumise à validation administrative."
                : teacher ? null : studentQuota(actor, debut, fin, now, self);
        if (!conflicts.isEmpty()) {
            boolean onlyStudents = conflicts.stream().allMatch(r -> Hibernate.getClass(r.getTitulaire()) == Etudiant.class);
            if (!teacher || !onlyStudents || waitReason != null) {
                throw new ConflitException("Cette salle est déjà réservée sur ce créneau.");
            }
            // Règle 3 : pas de remplacement de dernière minute.
            if (!policy.teacherMayReplaceStudents(true, debut)) throw policy.lateReplacement();
        }
        return new Plan(waitReason, conflicts);
    }

    /** Enregistre la décision prise par {@link #plan}. */
    private Reservation apply(Reservation booking, Room room, Utilisateur actor, LocalDateTime debut, LocalDateTime fin,
            Plan plan, String email, ReservationSerie serie, boolean notify) {
        boolean creating = booking.getId() == null;
        booking.setRoom(room);
        booking.setTitulaire(actor);
        booking.setDebut(debut);
        booking.setFin(fin);
        booking.setPresenceLe(null);
        booking.setSerie(serie);
        change(booking, plan.waitReason() == null ? StatutReservation.CONFIRMEE : StatutReservation.EN_ATTENTE,
                plan.waitReason(), email);
        for (var replaced : plan.replaced()) {
            change(replaced, StatutReservation.REMPLACEE, REMPLACEMENT, email);
            mail.enqueue(replaced, ReservationEvent.PRIORITE, alternatives(replaced));
        }
        if (notify) {
            mail.enqueue(booking, plan.waitReason() != null ? ReservationEvent.DEMANDE
                    : creating ? ReservationEvent.CONFIRMATION : ReservationEvent.MODIFICATION);
        }
        return booking;
    }

    /** Compte actif, profil étudiant ou enseignant, adresse vérifiée ; verrouillé pour les écritures. */
    private Utilisateur actor(String email, boolean lock) {
        var found = lock ? users.lockForLogin(email, AccountStatus.ACTIF) : users.findByEmailAndStatus(email, AccountStatus.ACTIF);
        var actor = found.orElseThrow(() -> new AccessDeniedException("Compte inactif."));
        var profile = Hibernate.getClass(actor);
        if (profile != Enseignant.class && profile != Etudiant.class) throw new AccessDeniedException("Profil non autorisé.");
        if (actor.getEmailVerifiedAt() == null) {
            throw new ConflitException("Vérifiez votre adresse universitaire avant de réserver.");
        }
        return actor;
    }

    private Utilisateur teacher(Utilisateur actor) {
        if (Hibernate.getClass(actor) != Enseignant.class) {
            throw new AccessDeniedException("Seuls les enseignants peuvent réserver de manière récurrente.");
        }
        return actor;
    }

    /** Règle 1 : réservations à venir et heures de la semaine, réservation demandée incluse. */
    private String studentQuota(Utilisateur actor, LocalDateTime debut, LocalDateTime fin, LocalDateTime now, long self) {
        long upcoming = reservations.countUpcoming(actor.getId(), now, self, StatutReservation.ACTIFS) + 1;
        var weekStart = debut.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
        var total = Duration.between(debut, fin);
        for (var other : reservations.forUserBetween(actor.getId(), weekStart, weekStart.plusWeeks(1), self,
                StatutReservation.ACTIFS)) {
            total = total.plus(Duration.between(other.getDebut(), other.getFin()));
        }
        return policy.studentQuotaExcess(upcoming, total);
    }

    /** Règle 3 : salles libres comparables proposées à l'étudiant remplacé. */
    private List<Room> alternatives(Reservation replaced) {
        var origin = replaced.getRoom();
        var filter = new RoomFilter(origin.getCapacite(), null, null, null, replaced.getDebut(), replaced.getFin());
        return rooms.findAll(RoomSpecifications.matching(filter, false), Sort.by("capacite", "nom")).stream()
                .filter(r -> !r.getId().equals(origin.getId()) && !r.isValidationRequise())
                .limit(3).toList();
    }

    private void change(Reservation booking, StatutReservation statut, String motif, String author) {
        booking.setStatut(statut);
        booking.setMotif(motif);
        reservations.save(booking);
        history.save(new ReservationHistorique(booking, author, clock.instant()));
    }

    // ---------------------------------------------------------------- outils

    private Room lockRoom(long id) {
        return rooms.lockForScheduling(id)
                .orElseThrow(() -> new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE));
    }

    private long ownedRoomId(long id, String email) {
        return reservations.ownedRoomId(id, email)
                .orElseThrow(() -> new RessourceIntrouvableException("Réservation introuvable."));
    }

    private Reservation ownedAfterLock(long id, String email, long expectedRoom) {
        var booking = reservations.findByIdAndTitulaireEmail(id, email)
                .orElseThrow(() -> new RessourceIntrouvableException("Réservation introuvable."));
        if (booking.getRoom().getId() != expectedRoom) {
            throw new ConflitException("La réservation a changé de salle. Actualisez la liste.");
        }
        return booking;
    }

    private Reservation lockedById(long id) {
        long roomId = reservations.roomIdOf(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Réservation introuvable."));
        lockRoom(roomId);
        var booking = reservations.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Réservation introuvable."));
        if (booking.getRoom().getId() != roomId) {
            throw new ConflitException("La réservation a changé de salle. Actualisez la liste.");
        }
        return booking;
    }

    private void requireActive(Reservation booking) {
        if (!booking.getStatut().actif()) throw new ConflitException("Cette réservation n’est plus active.");
    }

    private void requirePending(Reservation booking, String action) {
        if (booking.getStatut() != StatutReservation.EN_ATTENTE) {
            throw new ConflitException("Seule une demande en attente peut être " + action + ".");
        }
    }

    private void requireUpcoming(Reservation booking) {
        if (!booking.getDebut().isAfter(policy.now())) throw new ConflitException("Cette réservation a déjà commencé.");
    }

    private static Long serieId(Reservation r) {
        return r.getSerie() == null ? null : r.getSerie().getId();
    }

    private ReservationDetails details(Reservation r) {
        var room = r.getRoom();
        return new ReservationDetails(r.getId(), room.getId(), room.getNom(), room.getBatiment(),
                r.getDebut(), r.getFin(), r.getStatut(), r.getMotif(), r.getPresenceLe() != null, serieId(r));
    }

    private AdminReservationDetails adminDetails(Reservation r) {
        var room = r.getRoom();
        var holder = r.getTitulaire();
        return new AdminReservationDetails(r.getId(), room.getId(), room.getNom(), room.getBatiment(),
                r.getDebut(), r.getFin(), r.getStatut(), r.getMotif(), holder.getEmail(),
                AccountService.roleOf(Hibernate.getClass(holder)), serieId(r));
    }
}
