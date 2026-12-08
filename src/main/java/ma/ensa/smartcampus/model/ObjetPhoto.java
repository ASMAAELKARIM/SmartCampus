package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Photo d'une annonce, dans sa propre table pour que les recherches ne chargent pas les images. */
@Entity
@Table(name = "objet_photos")
@Getter
@Setter
@NoArgsConstructor
public class ObjetPhoto {
    @Id
    @Column(name = "objet_id")
    private Long objetId;
    @Column(nullable = false)
    private byte[] contenu;

    public ObjetPhoto(Long objetId, byte[] contenu) {
        this.objetId = objetId;
        this.contenu = contenu;
    }
}
