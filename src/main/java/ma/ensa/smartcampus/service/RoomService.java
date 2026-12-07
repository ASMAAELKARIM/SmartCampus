package ma.ensa.smartcampus.service;

import ma.ensa.smartcampus.dto.RoomRequest;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import ma.ensa.smartcampus.exception.ConflitException;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import ma.ensa.smartcampus.exception.RessourceIntrouvableException;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.TypeEquipement;
import ma.ensa.smartcampus.dto.RoomDetails;
import ma.ensa.smartcampus.dto.RoomFilter;
import ma.ensa.smartcampus.repository.RoomRepository;
import ma.ensa.smartcampus.repository.specification.RoomSpecifications;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Gestion des salles : lecture, création, mise à jour et suppression.
 */
@Service
public class RoomService {

    public static final String MESSAGE_NOM_OBLIGATOIRE = "Le nom de la salle est obligatoire.";
    public static final String MESSAGE_NOM_LONGUEUR =
            "Le nom de la salle doit contenir entre 2 et 100 caractères.";
    public static final String MESSAGE_CAPACITE_OBLIGATOIRE = "La capacité de la salle est obligatoire.";
    public static final String MESSAGE_CAPACITE_POSITIVE =
            "La capacité de la salle doit être strictement positive.";
    public static final String MESSAGE_NOM_DEJA_UTILISE = "Une salle porte déjà ce nom dans ce bâtiment.";
    public static final String MESSAGE_SALLE_INTROUVABLE = "Salle introuvable.";
    public static final String MESSAGE_DONNEES_OBLIGATOIRES =
            "Les informations de la salle sont obligatoires.";
    public static final String MESSAGE_SUPPRESSION_IMPOSSIBLE =
            "La salle ne peut pas être supprimée car elle est encore utilisée.";

    private static final int LONGUEUR_MINIMALE_DU_NOM = 2;
    private static final int LONGUEUR_MAXIMALE_DU_NOM = 100;

    private final RoomRepository rooms;

    public RoomService(RoomRepository rooms) {
        this.rooms = rooms;
    }

    @Transactional(readOnly = true)
    public List<RoomDetails> search(RoomFilter filter, boolean teacher) {
        if (filter.debut() != null || filter.fin() != null) {
            RoomPeriods.requireBookable(filter.debut(), filter.fin());
        }
        var matches = rooms.findAll(RoomSpecifications.matching(filter, teacher), Sort.by("nom", "id"));
        Set<Long> occupied = teacher && filter.debut() != null && !matches.isEmpty()
                ? rooms.reservedRooms(matches.stream().map(Room::getId).toList(), filter.debut(), filter.fin())
                : Set.of();
        return matches.stream().map(room -> details(room, occupied.contains(room.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public RoomDetails getDetails(long id) {
        return details(getRoomById(id));
    }

    public RoomDetails details(Room room) {
        return details(room, false);
    }

    private RoomDetails details(Room room, boolean priorityRequired) {
        return new RoomDetails(room.getId(), room.getNom(), room.getCapacite(),
                room.getEquipements().stream().sorted().toList(), room.getDateCreation(), room.getDateModification(),
                room.getBatiment(), room.getAccessiblePmr(), priorityRequired, room.isValidationRequise());
    }

    public List<Room> getAllRooms() {
        return rooms.findAll();
    }

    public Room getRoomById(Long id) {
        if (id == null) {
            throw new RequeteInvalideException(MESSAGE_DONNEES_OBLIGATOIRES);
        }
        Optional<Room> salle = rooms.findById(id);
        if (salle.isEmpty()) {
            throw new RessourceIntrouvableException(MESSAGE_SALLE_INTROUVABLE);
        }
        return salle.get();
    }

    @Transactional
    public Room createRoom(RoomRequest request) {
        String nom = validerEtNormaliser(request);
        String batiment = batiment(request);
        if (rooms.existsByNomAndBatiment(nom, batiment)) {
            throw new ConflitException(MESSAGE_NOM_DEJA_UTILISE);
        }
        try {
            var room = new Room(nom, request.capacite(), equipementsDe(request));
            room.setBatiment(batiment);
            room.setAccessiblePmr(request.accessiblePmr());
            room.setValidationRequise(Boolean.TRUE.equals(request.validationRequise()));
            return rooms.saveAndFlush(room);
        } catch (DataIntegrityViolationException exception) {
            // La contrainte d'unicité de la base protège contre une création concurrente.
            throw new ConflitException(MESSAGE_NOM_DEJA_UTILISE);
        }
    }

    @Transactional
    public Room updateRoom(Long id, RoomRequest request) {
        if (id == null) {
            throw new RequeteInvalideException(MESSAGE_DONNEES_OBLIGATOIRES);
        }
        Room salle = getRoomById(id);
        String nom = validerEtNormaliser(request);
        String batiment = batiment(request);
        if (rooms.existsByNomAndBatimentAndIdNot(nom, batiment, id)) {
            throw new ConflitException(MESSAGE_NOM_DEJA_UTILISE);
        }
        salle.setNom(nom);
        salle.setCapacite(request.capacite());
        salle.setBatiment(batiment);
        salle.setAccessiblePmr(request.accessiblePmr());
        salle.setValidationRequise(Boolean.TRUE.equals(request.validationRequise()));
        salle.getEquipements().clear();
        salle.getEquipements().addAll(equipementsDe(request));
        try {
            return rooms.saveAndFlush(salle);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflitException(MESSAGE_NOM_DEJA_UTILISE);
        }
    }

    @Transactional
    public void deleteRoom(Long id) {
        if (id == null) {
            throw new RequeteInvalideException(MESSAGE_DONNEES_OBLIGATOIRES);
        }
        if (!rooms.existsById(id)) {
            throw new RessourceIntrouvableException(MESSAGE_SALLE_INTROUVABLE);
        }
        try {
            rooms.deleteById(id);
            rooms.flush();
        } catch (DataIntegrityViolationException exception) {
            // Une salle référencée par d'autres données ne peut pas être supprimée.
            throw new ConflitException(MESSAGE_SUPPRESSION_IMPOSSIBLE);
        }
    }

    private String validerEtNormaliser(RoomRequest request) {
        if (request == null) {
            throw new RequeteInvalideException(MESSAGE_DONNEES_OBLIGATOIRES);
        }
        String nom = request.nom() == null ? null : request.nom().trim();
        if (nom == null || nom.isEmpty()) {
            throw new RequeteInvalideException(MESSAGE_NOM_OBLIGATOIRE);
        }
        if (nom.length() < LONGUEUR_MINIMALE_DU_NOM || nom.length() > LONGUEUR_MAXIMALE_DU_NOM) {
            throw new RequeteInvalideException(MESSAGE_NOM_LONGUEUR);
        }
        if (request.capacite() == null) {
            throw new RequeteInvalideException(MESSAGE_CAPACITE_OBLIGATOIRE);
        }
        if (request.capacite() <= 0) {
            throw new RequeteInvalideException(MESSAGE_CAPACITE_POSITIVE);
        }
        return nom;
    }

    private String batiment(RoomRequest request) {
        String value = request.batiment() == null ? "" : request.batiment().strip();
        if (value.isEmpty() || value.length() > 100) {
            throw new RequeteInvalideException("Le bâtiment doit contenir entre 1 et 100 caractères.");
        }
        return value;
    }

    private static Set<TypeEquipement> equipementsDe(RoomRequest request) {
        Set<TypeEquipement> equipements = new LinkedHashSet<>();
        if (request.equipements() != null) {
            request.equipements().stream().filter(Objects::nonNull).forEach(equipements::add);
        }
        return equipements;
    }
}
