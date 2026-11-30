package ma.ensa.smartcampus.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.RoomBlockDetails;
import ma.ensa.smartcampus.dto.RoomBlockRequest;
import ma.ensa.smartcampus.exception.*;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.RoomBlock;
import ma.ensa.smartcampus.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class RoomBlockService {
    private final ReservationRepository reservations;
    private final RoomRepository rooms;
    private final RoomBlockRepository blocks;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<RoomBlockDetails> upcoming(long roomId) {
        if (!rooms.existsById(roomId)) throw new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE);
        return blocks.findByRoomIdAndLeveLeIsNullAndFinAfterOrderByDebut(roomId, now())
                .stream().map(this::details).toList();
    }

    public RoomBlockDetails create(long roomId, RoomBlockRequest request, String actor) {
        RoomPeriods.requireOrdered(request.debut(), request.fin());
        var room = lockRoom(roomId);
        if (!request.fin().isAfter(now())) {
            throw new RequeteInvalideException("Ce créneau est déjà terminé.");
        }
        if (!reservations.conflicting(roomId, request.debut(), request.fin()).isEmpty()) {
            throw new ConflitException("Une réservation existe sur ce créneau.");
        }
        if (blocks.overlapsRoom(room, request.debut(), request.fin())) {
            throw new ConflitException("Un blocage existe déjà sur tout ou partie de ce créneau.");
        }
        var block = new RoomBlock();
        block.setRoom(room);
        block.setDebut(request.debut());
        block.setFin(request.fin());
        block.setMotif(request.motif().strip());
        block.setCreeLe(now());
        block.setCreePar(actor);
        return details(blocks.save(block));
    }

    public void release(long roomId, long blockId, String actor) {
        lockRoom(roomId);
        var block = blocks.findByIdAndRoomId(blockId, roomId)
                .orElseThrow(() -> new RessourceIntrouvableException("Blocage introuvable."));
        if (block.getLeveLe() == null) {
            block.setLeveLe(now());
            block.setLevePar(actor);
        }
    }

    private Room lockRoom(long id) {
        return rooms.lockForScheduling(id)
                .orElseThrow(() -> new RessourceIntrouvableException(RoomService.MESSAGE_SALLE_INTROUVABLE));
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), RoomPeriods.CAMPUS);
    }

    private RoomBlockDetails details(RoomBlock block) {
        return new RoomBlockDetails(block.getId(), block.getDebut(), block.getFin(), block.getMotif());
    }
}
