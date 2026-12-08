package ma.ensa.smartcampus.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.RoomBlock;
import ma.ensa.smartcampus.repository.specification.RoomSpecifications;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface RoomBlockRepository extends JpaRepository<RoomBlock, Long>, JpaSpecificationExecutor<RoomBlock> {
    default boolean overlapsRoom(Room room, LocalDateTime debut, LocalDateTime fin) {
        return exists((block, query, cb) -> cb.and(cb.equal(block.get("room"), room),
                RoomSpecifications.overlaps(block, cb, debut, fin)));
    }

    /** Blocages non levés et pas encore terminés ; une fin nulle signifie « jusqu'à réparation ». */
    @Query("""
            select b from RoomBlock b where b.room.id = :roomId and b.leveLe is null
              and (b.fin is null or b.fin > :now) order by b.debut
            """)
    List<RoomBlock> upcoming(long roomId, LocalDateTime now);

    Optional<RoomBlock> findByIdAndRoomId(long id, long roomId);

    /** Blocage en cours créé à partir d'un incident (SC-43). */
    Optional<RoomBlock> findFirstByIncidentIdAndLeveLeIsNull(long incidentId);

    boolean existsByIncidentIdAndLeveLeIsNull(long incidentId);
}
