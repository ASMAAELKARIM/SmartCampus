package ma.ensa.smartcampus.repository.specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.LocalDateTime;
import ma.ensa.smartcampus.model.Incident;
import ma.ensa.smartcampus.model.RoomBlock;
import ma.ensa.smartcampus.model.StatutIncident;
import ma.ensa.smartcampus.model.Reservation;
import ma.ensa.smartcampus.model.StatutReservation;
import ma.ensa.smartcampus.entity.Etudiant;
import java.util.ArrayList;
import ma.ensa.smartcampus.dto.RoomFilter;
import ma.ensa.smartcampus.model.Room;
import org.springframework.data.jpa.domain.Specification;

public final class RoomSpecifications {
    private RoomSpecifications() {}

    public static Specification<Room> matching(RoomFilter filter, boolean teacher) {
        return (room, query, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (filter.batiment() != null && !filter.batiment().isBlank()) {
                predicates.add(builder.equal(builder.lower(room.get("batiment")),
                        filter.batiment().strip().toLowerCase(java.util.Locale.ROOT)));
            }
            if (filter.accessiblePmr() != null) {
                predicates.add(builder.equal(room.get("accessiblePmr"), filter.accessiblePmr()));
            }
            if (filter.capaciteMin() != null) {
                predicates.add(builder.greaterThanOrEqualTo(room.get("capacite"), filter.capaciteMin()));
            }
            if (filter.equipement() != null) {
                predicates.add(builder.isMember(filter.equipement(), room.get("equipements")));
                // SC-52 : un équipement visé par un incident ouvert est hors service.
                var broken = query.subquery(Integer.class);
                var incident = broken.from(Incident.class);
                broken.select(builder.literal(1)).where(builder.equal(incident.get("room"), room),
                        builder.equal(incident.get("equipement"), filter.equipement()),
                        incident.get("statut").in(StatutIncident.OUVERTS));
                predicates.add(builder.not(builder.exists(broken)));
            }
            if (filter.debut() != null) {
                var conflicts = query.subquery(Integer.class);
                var block = conflicts.from(RoomBlock.class);
                conflicts.select(builder.literal(1)).where(builder.equal(block.get("room"), room),
                        overlaps(block, builder, filter.debut(), filter.fin()));
                predicates.add(builder.not(builder.exists(conflicts)));
                var occupied = query.subquery(Integer.class);
                var booking = occupied.from(Reservation.class);
                var overlap = builder.and(builder.equal(booking.get("room"), room),
                        booking.get("statut").in(StatutReservation.ACTIFS),
                        builder.lessThan(booking.get("debut"), filter.fin()), builder.greaterThan(booking.get("fin"), filter.debut()));
                if (teacher) {
                    // Les réservations étudiantes ne gênent pas un enseignant prioritaire,
                    // sauf dans une salle soumise à validation (pas de remplacement automatique).
                    overlap = builder.and(overlap, builder.or(builder.isTrue(room.get("validationRequise")),
                            builder.notEqual(booking.join("titulaire").type(), Etudiant.class)));
                }
                occupied.select(builder.literal(1)).where(overlap);
                predicates.add(builder.not(builder.exists(occupied)));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Predicate overlaps(Root<RoomBlock> block, CriteriaBuilder cb, LocalDateTime debut, LocalDateTime fin) {
        var start = block.<LocalDateTime>get("debut");
        var released = block.<LocalDateTime>get("leveLe");
        // Une fin nulle = blocage « jusqu'à réparation » (SC-43) : il couvre tout créneau à partir de son début.
        return cb.and(cb.lessThan(start, fin),
                cb.or(cb.isNull(block.get("fin")), cb.greaterThan(block.get("fin"), debut)),
                cb.or(cb.isNull(released), cb.and(cb.greaterThan(released, start), cb.greaterThan(released, debut))));
    }
}
