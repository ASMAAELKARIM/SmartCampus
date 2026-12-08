package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "room_blocks")
@Getter
@Setter
public class RoomBlock {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;
    private LocalDateTime debut;
    private LocalDateTime fin;
    @Column(length = 300)
    private String motif;
    private String creePar;
    private LocalDateTime creeLe;
    private LocalDateTime leveLe;
    private String levePar;
    /** Incident à l'origine du blocage (SC-43), sinon null. Une fin nulle = « jusqu'à réparation ». */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incident_id")
    private Incident incident;
}
