package ma.ensa.smartcampus.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.RoomScheduleSlot;
import ma.ensa.smartcampus.dto.RoomScheduleSlot.Etat;
import ma.ensa.smartcampus.entity.Enseignant;
import ma.ensa.smartcampus.exception.RessourceIntrouvableException;
import ma.ensa.smartcampus.repository.ReservationRepository;
import ma.ensa.smartcampus.repository.RoomBlockRepository;
import ma.ensa.smartcampus.repository.RoomRepository;
import ma.ensa.smartcampus.repository.specification.RoomSpecifications;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RoomScheduleService {
    private final RoomRepository rooms;
    private final ReservationRepository reservations;
    private final RoomBlockRepository blocks;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<RoomScheduleSlot> forDay(long roomId, LocalDate date) {
        if (!rooms.existsById(roomId)) throw new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE);
        var start = date.atTime(RoomPeriods.MORNING_START);
        var end = date.atTime(RoomPeriods.AFTERNOON_END);
        var occupied = new ArrayList<RoomScheduleSlot>();
        for (var booking : reservations.conflicting(roomId, start, end)) {
            var status = Hibernate.getClass(booking.getTitulaire()) == Enseignant.class
                    ? Etat.RESERVE_ENSEIGNANT : Etat.RESERVE_ETUDIANT;
            occupied.add(new RoomScheduleSlot(booking.getDebut(), booking.getFin(), status));
        }
        var outages = blocks.findAll((block, query, cb) -> cb.and(cb.equal(block.get("room").get("id"), roomId),
                RoomSpecifications.overlaps(block, cb, start, end)));
        for (var block : outages) {
            // Sans fin (« jusqu'à réparation »), le blocage occupe toute la journée affichée.
            var until = block.getFin() == null || block.getFin().isAfter(end) ? end : block.getFin();
            if (block.getLeveLe() != null && block.getLeveLe().isBefore(until)) until = block.getLeveLe();
            occupied.add(new RoomScheduleSlot(block.getDebut(), until, Etat.BLOQUE));
        }
        occupied.sort(Comparator.comparing(RoomScheduleSlot::debut));
        var slots = new ArrayList<RoomScheduleSlot>();
        appendWindow(slots, occupied, start, date.atTime(RoomPeriods.MORNING_END));
        appendWindow(slots, occupied, date.atTime(RoomPeriods.AFTERNOON_START), end);
        return slots;
    }

    private void appendWindow(List<RoomScheduleSlot> slots, List<RoomScheduleSlot> occupied,
            LocalDateTime start, LocalDateTime end) {
        var cursor = start;
        for (var entry : occupied) {
            if (!entry.debut().isBefore(end) || !entry.fin().isAfter(cursor)) continue;
            if (cursor.isBefore(entry.debut())) {
                slots.add(new RoomScheduleSlot(cursor, entry.debut(), Etat.LIBRE));
                cursor = entry.debut();
            }
            var until = entry.fin().isBefore(end) ? entry.fin() : end;
            slots.add(new RoomScheduleSlot(cursor, until, entry.etat()));
            cursor = until;
        }
        if (cursor.isBefore(end)) slots.add(new RoomScheduleSlot(cursor, end, Etat.LIBRE));
    }
}
