package ma.ensa.smartcampus.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.model.Room;
import ma.ensa.smartcampus.model.RoomBlock;
import ma.ensa.smartcampus.repository.specification.RoomSpecifications;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RoomBlockRepository extends JpaRepository<RoomBlock, Long>, JpaSpecificationExecutor<RoomBlock> {
    default boolean overlapsRoom(Room room, LocalDateTime debut, LocalDateTime fin) {
        return exists((block, query, cb) -> cb.and(cb.equal(block.get("room"), room),
                RoomSpecifications.overlaps(block, cb, debut, fin)));
    }

    List<RoomBlock> findByRoomIdAndLeveLeIsNullAndFinAfterOrderByDebut(long roomId, LocalDateTime now);
    Optional<RoomBlock> findByIdAndRoomId(long id, long roomId);
}
