package ma.ensa.smartcampus.service;

import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.DemandeAdminDetails;
import ma.ensa.smartcampus.dto.DemandeDetails;
import ma.ensa.smartcampus.dto.ObjetAdminDetails;
import ma.ensa.smartcampus.dto.ObjetDetails;
import ma.ensa.smartcampus.dto.ObjetFilter;
import ma.ensa.smartcampus.dto.ObjetHistoryEntry;
import ma.ensa.smartcampus.dto.ObjetPage;
import ma.ensa.smartcampus.dto.ObjetRequest;
import ma.ensa.smartcampus.dto.ObjetSummary;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import ma.ensa.smartcampus.exception.RessourceIntrouvableException;
import ma.ensa.smartcampus.model.CategorieObjet;
import ma.ensa.smartcampus.model.DemandeRestitution;
import ma.ensa.smartcampus.model.ObjetAction;
import ma.ensa.smartcampus.model.ObjetEvent;
import ma.ensa.smartcampus.model.ObjetPerdu;
import ma.ensa.smartcampus.model.ObjetPhoto;
import ma.ensa.smartcampus.model.StatutDemande;
import ma.ensa.smartcampus.model.StatutObjet;
import ma.ensa.smartcampus.model.TypeAnnonce;
import ma.ensa.smartcampus.repository.DemandeRestitutionRepository;
import ma.ensa.smartcampus.repository.ObjetActionRepository;
import ma.ensa.smartcampus.repository.ObjetPhotoRepository;
import ma.ensa.smartcampus.repository.ObjetRepository;
import ma.ensa.smartcampus.repository.RoomRepository;
import ma.ensa.smartcampus.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Module LOST : annonces d'objets perdus et trouvés, rapprochement, restitution vérifiée et conservation. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ObjetService {
    public static final int PAGE_SIZE = 12;
    public static final int MAX_PHOTO_BYTES = 2 * 1024 * 1024;
    /** Note d'historique du bouton « Je l'ai trouvé » : une seule fois par personne et par annonce. */
    static final String NOTE_TROUVE = "Un membre du campus indique avoir trouvé l'objet.";

    private final ObjetRepository objets;
    private final ObjetPhotoRepository photos;
    private final DemandeRestitutionRepository demandes;
    private final ObjetActionRepository actions;
    private final RoomRepository rooms;
    private final UserRepository users;
    private final ObjetMailService mail;
    private final Clock clock;
    @Value("${app.lost.retention-days:90}") private int retentionDays;

    // ---------------------------------------------------------------- SC-38 : déclaration

    @Transactional
    public ObjetDetails declare(ObjetRequest request, String email) {
        var author = activeUser(email);
        var objet = new ObjetPerdu();
        objet.setReference(nextReference());
        objet.setType(request.type());
        objet.setAuteur(author);
        objet.setStatut(StatutObjet.OUVERT);
        objet.setDateDeclaration(clock.instant());
        apply(objet, request);
        objets.save(objet);
        record(objet, "Annonce publiée.", email);
        return details(objet, email);
    }

    /** L'auteur corrige son annonce tant qu'aucune demande n'est en cours. Le type ne change pas. */
    @Transactional
    public ObjetDetails update(long id, ObjetRequest request, String email) {
        var objet = ownedOpen(id, email);
        if (request.type() != objet.getType()) {
            throw new RequeteInvalideException("Le type d’une annonce ne peut pas être modifié : retirez-la et publiez-en une nouvelle.");
        }
        apply(objet, request);
        if (objet.getCategorie() == CategorieObjet.PAPIERS && objet.getPhotoType() != null) {
            dropPhoto(objet);
        }
        record(objet, "Annonce modifiée.", email);
        return details(objet, email);
    }

    @Transactional
    public ObjetDetails withdraw(long id, String email) {
        var objet = ownedOpen(id, email);
        close(objet, "Annonce retirée par son auteur.", email);
        return details(objet, email);
    }

    private void apply(ObjetPerdu objet, ObjetRequest request) {
        if (request.date().isAfter(LocalDate.now(clock.withZone(RoomPeriods.CAMPUS)))) {
            throw new RequeteInvalideException("La date ne peut pas être dans le futur.");
        }
        String hidden = request.detailCache() == null ? "" : request.detailCache().strip();
        if (objet.getType() == TypeAnnonce.TROUVE && hidden.isEmpty()) {
            throw new RequeteInvalideException(
                    "Indiquez un détail caché (signe distinctif) : il permettra de vérifier le vrai propriétaire.");
        }
        objet.setCategorie(request.categorie());
        objet.setTitre(request.titre().strip());
        objet.setDescription(request.description().strip());
        objet.setLieu(request.lieu().strip());
        objet.setRoom(request.salleId() == null ? null : rooms.findById(request.salleId())
                .orElseThrow(() -> new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE)));
        objet.setDateObjet(request.date());
        objet.setDetailCache(objet.getType() == TypeAnnonce.TROUVE ? hidden : null);
    }

    // ---------------------------------------------------------------- SC-38 : photo

    /** Photo facultative : JPEG, PNG ou WebP de 2 Mo au plus, jamais pour des cartes ou papiers d'identité. */
    @Transactional
    public ObjetDetails setPhoto(long id, byte[] content, String email) {
        var objet = ownedOpen(id, email);
        if (objet.getCategorie() == CategorieObjet.PAPIERS) {
            throw new RequeteInvalideException("Pas de photo pour les cartes et papiers : elle exposerait l’identité du propriétaire.");
        }
        if (content.length == 0 || content.length > MAX_PHOTO_BYTES) {
            throw new RequeteInvalideException("La photo doit peser 2 Mo au plus.");
        }
        String type = imageType(content);
        if (type == null) {
            throw new RequeteInvalideException("Formats acceptés : JPG, PNG ou WebP.");
        }
        var photo = photos.findById(objet.getId()).orElseGet(() -> new ObjetPhoto(objet.getId(), null));
        photo.setContenu(content);
        photos.save(photo);
        objet.setPhotoType(type);
        record(objet, "Photo ajoutée.", email);
        return details(objet, email);
    }

    @Transactional
    public ObjetDetails deletePhoto(long id, String email) {
        var objet = ownedOpen(id, email);
        if (objet.getPhotoType() != null) {
            dropPhoto(objet);
            record(objet, "Photo retirée.", email);
        }
        return details(objet, email);
    }

    public record Photo(String type, byte[] content) {}

    public Photo photo(long id) {
        var objet = objets.findById(id).filter(o -> o.getPhotoType() != null)
                .orElseThrow(() -> new RessourceIntrouvableException("Photo introuvable."));
        return new Photo(objet.getPhotoType(), photos.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Photo introuvable.")).getContenu());
    }

    /** Le type est lu dans le contenu (signature du fichier), pas dans ce que le navigateur déclare. */
    static String imageType(byte[] b) {
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
        if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
        return null;
    }

    private void dropPhoto(ObjetPerdu objet) {
        photos.deleteById(objet.getId());
        objet.setPhotoType(null);
    }

    // ---------------------------------------------------------------- SC-39 : recherche

    public ObjetPage search(ObjetFilter filter) {
        int page = filter.page() == null || filter.page() < 0 ? 0 : filter.page();
        Specification<ObjetPerdu> spec = (root, query, cb) -> {
            var where = new ArrayList<Predicate>();
            where.add(filter.statut() == null ? root.get("statut").in(StatutObjet.ACTIFS)
                    : cb.equal(root.get("statut"), filter.statut()));
            if (filter.type() != null) where.add(cb.equal(root.get("type"), filter.type()));
            if (filter.categorie() != null) where.add(cb.equal(root.get("categorie"), filter.categorie()));
            if (filter.du() != null) where.add(cb.greaterThanOrEqualTo(root.get("dateObjet"), filter.du()));
            if (filter.au() != null) where.add(cb.lessThanOrEqualTo(root.get("dateObjet"), filter.au()));
            if (filter.lieu() != null && !filter.lieu().isBlank()) {
                where.add(cb.like(cb.lower(root.get("lieu")), like(filter.lieu()), '\\'));
            }
            if (filter.q() != null && !filter.q().isBlank()) {
                where.add(cb.or(cb.like(cb.lower(root.get("titre")), like(filter.q()), '\\'),
                        cb.like(cb.lower(root.get("description")), like(filter.q()), '\\')));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        var result = objets.findAll(spec, PageRequest.of(page, PAGE_SIZE,
                Sort.by(Sort.Order.desc("dateObjet"), Sort.Order.desc("id"))));
        return new ObjetPage(result.getContent().stream().map(this::summary).toList(), page,
                result.getTotalPages(), result.getTotalElements());
    }

    private static String like(String text) {
        return "%" + text.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    public ObjetDetails get(long id, String email) {
        var objet = objets.findWithAuthorById(id).orElseThrow(this::notFound);
        boolean mine = objet.getAuteur().getEmail().equals(email);
        // Une annonce close reste visible pour son auteur, pas pour les autres.
        if (!mine && !StatutObjet.ACTIFS.contains(objet.getStatut())) throw notFound();
        return details(objet, email);
    }

    public List<ObjetDetails> mine(String email) {
        return objets.findByAuteurEmailOrderByDateDeclarationDesc(email).stream().map(o -> details(o, email)).toList();
    }

    // ---------------------------------------------------------------- SC-56 : rapprochement

    /**
     * Objets trouvés pouvant correspondre à un objet perdu : même catégorie, trouvés le jour de la perte ou
     * après, encore actifs. Ceux du même lieu ou partageant des mots du titre passent en premier.
     */
    public List<ObjetSummary> matches(long id, String email) {
        var lost = objets.findWithAuthorById(id).filter(o -> o.getAuteur().getEmail().equals(email))
                .orElseThrow(this::notFound);
        if (lost.getType() != TypeAnnonce.PERDU) {
            throw new RequeteInvalideException("Le rapprochement concerne les objets perdus.");
        }
        var candidates = objets.findByTypeAndCategorieAndStatutInAndDateObjetGreaterThanEqualOrderByDateObjetAsc(
                TypeAnnonce.TROUVE, lost.getCategorie(), StatutObjet.ACTIFS, lost.getDateObjet(), PageRequest.of(0, 50));
        var words = words(lost.getTitre() + " " + lost.getLieu());
        return candidates.stream()
                .sorted(Comparator.comparingInt((ObjetPerdu found) -> -score(lost, found, words))
                        .thenComparing(ObjetPerdu::getDateObjet))
                .limit(10).map(this::summary).toList();
    }

    private static int score(ObjetPerdu lost, ObjetPerdu found, Set<String> words) {
        int score = 0;
        if (lost.getRoom() != null && found.getRoom() != null && lost.getRoom().getId().equals(found.getRoom().getId())) {
            score += 3;
        }
        var other = words(found.getTitre() + " " + found.getLieu() + " " + found.getDescription());
        score += (int) words.stream().filter(other::contains).count();
        return score;
    }

    private static Set<String> words(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(w -> w.length() > 2).collect(Collectors.toSet());
    }

    // ---------------------------------------------------------------- SC-40 : restitution

    /** « C'est à moi » sur un objet trouvé : la preuve reste privée, l'objet passe en vérification. */
    @Transactional
    public DemandeDetails claim(long id, String preuve, String email) {
        var claimant = activeUser(email);
        var objet = objets.lockById(id).orElseThrow(this::notFound);
        if (objet.getType() != TypeAnnonce.TROUVE) {
            throw new RequeteInvalideException("On ne réclame qu’un objet trouvé. Pour un objet perdu, utilisez « Je l’ai trouvé ».");
        }
        if (!StatutObjet.ACTIFS.contains(objet.getStatut())) throw notFound();
        if (objet.getAuteur().getId().equals(claimant.getId())) {
            throw new RequeteInvalideException("Vous avez vous-même déclaré cet objet.");
        }
        if (demandes.existsByObjetIdAndDemandeurEmailAndStatutIn(id, email, StatutDemande.ACTIVES)) {
            throw new ConflitException("Vous avez déjà une demande en cours pour cet objet.");
        }
        if (demandes.existsByObjetIdAndStatut(id, StatutDemande.ACCEPTEE)) {
            throw new ConflitException("Cet objet est déjà en cours de restitution.");
        }
        var demande = new DemandeRestitution();
        demande.setObjet(objet);
        demande.setDemandeur(claimant);
        demande.setPreuve(preuve.strip());
        demande.setStatut(StatutDemande.EN_ATTENTE);
        demande.setDateDemande(clock.instant());
        demandes.save(demande);
        objet.setStatut(StatutObjet.EN_VERIFICATION);
        record(objet, "Demande de restitution reçue de " + email + ".", email);
        mail.enqueue(objet, ObjetEvent.DEMANDE, email, null);
        return claimView(demande);
    }

    public List<DemandeDetails> myClaims(String email) {
        return demandes.findByDemandeurEmailOrderByDateDemandeDesc(email).stream().map(this::claimView).toList();
    }

    /** « Je l'ai trouvé » sur un objet perdu : l'auteur est prévenu ; l'objet est à déposer au bureau. */
    @Transactional
    public void reportFound(long id, String email) {
        activeUser(email);
        var objet = objets.lockById(id).orElseThrow(this::notFound);
        if (objet.getType() != TypeAnnonce.PERDU || objet.getStatut() != StatutObjet.OUVERT) throw notFound();
        if (objet.getAuteur().getEmail().equals(email)) {
            throw new RequeteInvalideException("C’est votre propre annonce : retirez-la si vous avez retrouvé l’objet.");
        }
        if (actions.existsByObjetIdAndAuteurAndNote(id, email, NOTE_TROUVE)) {
            throw new ConflitException("Vous avez déjà signalé avoir trouvé cet objet.");
        }
        record(objet, NOTE_TROUVE, email);
        mail.enqueue(objet, ObjetEvent.SIGNALE_TROUVE, objet.getAuteur().getEmail(), null);
    }

    // ---------------------------------------------------------------- SC-40 : administration

    /** Annonces pour l'administrateur : celles qui ont des demandes en attente d'abord. */
    public List<ObjetAdminDetails> adminList(StatutObjet statut) {
        var statuts = statut == null ? StatutObjet.ACTIFS : Set.of(statut);
        return objets.findByStatutInOrderByDateDeclarationDesc(statuts).stream()
                .map(o -> new ObjetAdminDetails(summary(o), o.getAuteur().getEmail(), o.getDetailCache(),
                        o.getDateDeclaration(), o.getDateCloture(),
                        demandes.countByObjetIdAndStatut(o.getId(), StatutDemande.EN_ATTENTE)))
                .sorted(Comparator.comparingLong((ObjetAdminDetails o) -> -o.demandesEnAttente()))
                .toList();
    }

    /** Demandes à traiter (en attente, puis acceptées en attente de remise), les plus anciennes d'abord. */
    public List<DemandeAdminDetails> adminClaims(StatutDemande statut) {
        var statuts = statut == null ? StatutDemande.ACTIVES : Set.of(statut);
        return demandes.findByStatutInOrderByDateDemandeAsc(statuts).stream().map(this::adminClaimView).toList();
    }

    /** La description correspond au détail caché : le demandeur viendra chercher l'objet au bureau. */
    @Transactional
    public DemandeAdminDetails accept(long claimId, String admin) {
        var demande = demandes.findById(claimId).orElseThrow(this::claimNotFound);
        var objet = objets.lockById(demande.getObjet().getId()).orElseThrow(this::notFound);
        requireStatus(demande, StatutDemande.EN_ATTENTE);
        if (demandes.existsByObjetIdAndStatut(objet.getId(), StatutDemande.ACCEPTEE)) {
            throw new ConflitException("Une autre demande est déjà acceptée pour cet objet.");
        }
        decide(demande, StatutDemande.ACCEPTEE, null, admin);
        record(objet, "Demande de " + demande.getDemandeur().getEmail() + " acceptée : remise au bureau à venir.", admin);
        mail.enqueue(objet, ObjetEvent.ACCEPTATION, demande.getDemandeur().getEmail(), null);
        return adminClaimView(demande);
    }

    /** Refus motivé (ou annulation d'une acceptation) ; sans autre demande, l'objet redevient ouvert. */
    @Transactional
    public DemandeAdminDetails refuse(long claimId, String motif, String admin) {
        var demande = demandes.findById(claimId).orElseThrow(this::claimNotFound);
        var objet = objets.lockById(demande.getObjet().getId()).orElseThrow(this::notFound);
        if (!StatutDemande.ACTIVES.contains(demande.getStatut())) {
            throw new ConflitException("Cette demande est déjà traitée.");
        }
        decide(demande, StatutDemande.REFUSEE, motif.strip(), admin);
        if (demandes.findByObjetIdAndStatutIn(objet.getId(), StatutDemande.ACTIVES).isEmpty()) {
            objet.setStatut(StatutObjet.OUVERT);
        }
        record(objet, "Demande de " + demande.getDemandeur().getEmail() + " refusée : " + demande.getMotif(), admin);
        mail.enqueue(objet, ObjetEvent.REFUS, demande.getDemandeur().getEmail(), demande.getMotif());
        return adminClaimView(demande);
    }

    /** Remise en main propre après vérification de la carte : l'objet est restitué, l'histoire est close. */
    @Transactional
    public DemandeAdminDetails handOver(long claimId, String admin) {
        var demande = demandes.findById(claimId).orElseThrow(this::claimNotFound);
        var objet = objets.lockById(demande.getObjet().getId()).orElseThrow(this::notFound);
        requireStatus(demande, StatutDemande.ACCEPTEE);
        var now = clock.instant();
        demande.setDecideur(admin);
        demande.setDateDecision(now);
        for (var other : demandes.findByObjetIdAndStatutIn(objet.getId(), Set.of(StatutDemande.EN_ATTENTE))) {
            decide(other, StatutDemande.REFUSEE, "L’objet a été restitué à son propriétaire.", admin);
            mail.enqueue(objet, ObjetEvent.REFUS, other.getDemandeur().getEmail(), other.getMotif());
        }
        objet.setStatut(StatutObjet.RESTITUE);
        objet.setDateCloture(now);
        record(objet, "Objet remis à " + demande.getDemandeur().getEmail() + " (carte vérifiée).", admin);
        mail.enqueue(objet, ObjetEvent.RESTITUTION, demande.getDemandeur().getEmail(), null);
        if (!objet.getAuteur().getId().equals(demande.getDemandeur().getId())) {
            mail.enqueue(objet, ObjetEvent.REMERCIEMENT, objet.getAuteur().getEmail(), null);
        }
        return adminClaimView(demande);
    }

    /** Modération : retire une annonce sans demande en cours (doublon, contenu inapproprié). */
    @Transactional
    public ObjetAdminDetails adminClose(long id, String motif, String admin) {
        var objet = objets.lockById(id).orElseThrow(this::notFound);
        if (objet.getStatut() != StatutObjet.OUVERT) {
            throw new ConflitException("Seule une annonce ouverte, sans demande en cours, peut être clôturée.");
        }
        close(objet, "Clôturée par l’administration : " + motif.strip(), admin);
        mail.enqueue(objet, ObjetEvent.CLOTURE, objet.getAuteur().getEmail(), motif.strip());
        return new ObjetAdminDetails(summary(objet), objet.getAuteur().getEmail(), objet.getDetailCache(),
                objet.getDateDeclaration(), objet.getDateCloture(), 0);
    }

    public List<ObjetHistoryEntry> adminHistory(long id) {
        objets.findById(id).orElseThrow(this::notFound);
        return actions.findByObjetIdOrderById(id).stream()
                .map(a -> new ObjetHistoryEntry(a.getStatut(), a.getNote(), a.getAuteur(), a.getDateAction())).toList();
    }

    // ---------------------------------------------------------------- SC-57 : conservation

    /** Clôt les annonces ouvertes depuis plus de 90 jours ; une annonce en vérification n'est jamais close. */
    @Transactional
    public int closeExpired() {
        var limit = clock.instant().minus(Duration.ofDays(retentionDays));
        int closed = 0;
        for (long id : objets.expired(StatutObjet.OUVERT, limit)) {
            var objet = objets.lockById(id).orElseThrow();
            if (objet.getStatut() != StatutObjet.OUVERT) continue;
            String why = "Aucune suite après " + retentionDays + " jours.";
            close(objet, "Clôturée automatiquement : " + why, "SmartCampus");
            mail.enqueue(objet, ObjetEvent.CLOTURE, objet.getAuteur().getEmail(), why);
            closed++;
        }
        return closed;
    }

    // ---------------------------------------------------------------- outils

    private void close(ObjetPerdu objet, String note, String actor) {
        objet.setStatut(StatutObjet.CLOTURE);
        objet.setDateCloture(clock.instant());
        record(objet, note, actor);
    }

    private void decide(DemandeRestitution demande, StatutDemande statut, String motif, String admin) {
        demande.setStatut(statut);
        demande.setMotif(motif);
        demande.setDecideur(admin);
        demande.setDateDecision(clock.instant());
    }

    private static void requireStatus(DemandeRestitution demande, StatutDemande expected) {
        if (demande.getStatut() != expected) {
            throw new ConflitException(expected == StatutDemande.EN_ATTENTE ? "Cette demande est déjà traitée."
                    : "Acceptez d’abord cette demande avant de remettre l’objet.");
        }
    }

    private ObjetPerdu ownedOpen(long id, String email) {
        var objet = objets.lockById(id).orElseThrow(this::notFound);
        if (!objet.getAuteur().getEmail().equals(email)) throw new AccessDeniedException("Cette annonce ne vous appartient pas.");
        if (objet.getStatut() != StatutObjet.OUVERT) {
            throw new ConflitException(objet.getStatut() == StatutObjet.EN_VERIFICATION
                    ? "Une demande de restitution est en cours de vérification : l’annonce ne peut plus être modifiée."
                    : "Cette annonce est close.");
        }
        return objet;
    }

    private void record(ObjetPerdu objet, String note, String author) {
        actions.save(new ObjetAction(objet, note, author, clock.instant()));
    }

    private String nextReference() {
        int year = LocalDate.ofInstant(clock.instant(), RoomPeriods.CAMPUS).getYear();
        return "OBJ-" + year + "-" + String.format("%04d", objets.nextReferenceNumber());
    }

    private Utilisateur activeUser(String email) {
        return users.findByEmailAndStatus(email, AccountStatus.ACTIF)
                .orElseThrow(() -> new AccessDeniedException("Compte inactif."));
    }

    private RessourceIntrouvableException notFound() {
        return new RessourceIntrouvableException("Annonce introuvable.");
    }

    private RessourceIntrouvableException claimNotFound() {
        return new RessourceIntrouvableException("Demande introuvable.");
    }

    ObjetSummary summary(ObjetPerdu o) {
        return new ObjetSummary(o.getId(), o.getReference(), o.getType(), o.getCategorie(), o.getTitre(),
                o.getDescription(), o.getLieu(), o.getRoom() == null ? null : o.getRoom().getNom(), o.getDateObjet(),
                o.getStatut(), o.getPhotoType() != null);
    }

    private ObjetDetails details(ObjetPerdu o, String email) {
        boolean mine = o.getAuteur().getEmail().equals(email);
        var myClaim = mine ? null : demandes.findByDemandeurEmailOrderByDateDemandeDesc(email).stream()
                .filter(d -> d.getObjet().getId().equals(o.getId())).findFirst().map(this::claimView).orElse(null);
        return new ObjetDetails(summary(o), mine, mine ? o.getDetailCache() : null, o.getDateDeclaration(), myClaim);
    }

    private DemandeDetails claimView(DemandeRestitution d) {
        var o = d.getObjet();
        return new DemandeDetails(d.getId(), o.getId(), o.getReference(), o.getTitre(), d.getPreuve(), d.getStatut(),
                d.getMotif(), d.getDateDemande(), d.getDateDecision(), o.getStatut());
    }

    private DemandeAdminDetails adminClaimView(DemandeRestitution d) {
        var who = d.getDemandeur();
        return new DemandeAdminDetails(d.getId(), summary(d.getObjet()), d.getObjet().getDetailCache(),
                (who.getFirstName() + " " + who.getLastName()).strip(), who.getEmail(), d.getPreuve(), d.getStatut(),
                d.getMotif(), d.getDecideur(), d.getDateDemande(), d.getDateDecision());
    }
}
