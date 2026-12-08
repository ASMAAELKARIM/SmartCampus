package ma.ensa.smartcampus.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.DemandeDetails;
import ma.ensa.smartcampus.dto.DemandeRequest;
import ma.ensa.smartcampus.dto.ObjetDetails;
import ma.ensa.smartcampus.dto.ObjetFilter;
import ma.ensa.smartcampus.dto.ObjetPage;
import ma.ensa.smartcampus.dto.ObjetRequest;
import ma.ensa.smartcampus.dto.ObjetSummary;
import ma.ensa.smartcampus.exception.RequeteInvalideException;
import ma.ensa.smartcampus.service.ObjetService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** SC-38, SC-39, SC-40, SC-56 : annonces d'objets perdus et trouvés pour tout compte actif. */
@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/objets", produces = MediaType.APPLICATION_JSON_VALUE)
public class ObjetController {
    private final ObjetService service;

    @GetMapping
    public ObjetPage search(@ModelAttribute ObjetFilter filter) {
        return service.search(filter);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ObjetDetails> declare(@Valid @RequestBody ObjetRequest request, Principal actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.declare(request, actor.getName()));
    }

    @GetMapping("/mes-annonces")
    public List<ObjetDetails> mine(Principal actor) {
        return service.mine(actor.getName());
    }

    @GetMapping("/mes-demandes")
    public List<DemandeDetails> myClaims(Principal actor) {
        return service.myClaims(actor.getName());
    }

    @GetMapping("/{id}")
    public ObjetDetails get(@PathVariable long id, Principal actor) {
        return service.get(id, actor.getName());
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ObjetDetails update(@PathVariable long id, @Valid @RequestBody ObjetRequest request, Principal actor) {
        return service.update(id, request, actor.getName());
    }

    @PostMapping("/{id}/retrait")
    public ObjetDetails withdraw(@PathVariable long id, Principal actor) {
        return service.withdraw(id, actor.getName());
    }

    /** La photo est envoyée telle quelle (corps binaire) ; la lecture s'arrête au-delà de 2 Mo. */
    @PutMapping(path = "/{id}/photo", consumes = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, "image/webp"})
    public ObjetDetails setPhoto(@PathVariable long id, HttpServletRequest request, Principal actor) throws IOException {
        byte[] content = request.getInputStream().readNBytes(ObjetService.MAX_PHOTO_BYTES + 1);
        if (content.length > ObjetService.MAX_PHOTO_BYTES) {
            throw new RequeteInvalideException("La photo doit peser 2 Mo au plus.");
        }
        return service.setPhoto(id, content, actor.getName());
    }

    @DeleteMapping("/{id}/photo")
    public ObjetDetails deletePhoto(@PathVariable long id, Principal actor) {
        return service.deletePhoto(id, actor.getName());
    }

    @GetMapping(path = "/{id}/photo", produces = {MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE, "image/webp"})
    public ResponseEntity<byte[]> photo(@PathVariable long id) {
        var photo = service.photo(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(photo.type()))
                .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(photo.content());
    }

    @GetMapping("/{id}/correspondances")
    public List<ObjetSummary> matches(@PathVariable long id, Principal actor) {
        return service.matches(id, actor.getName());
    }

    @PostMapping(path = "/{id}/demandes", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<DemandeDetails> claim(@PathVariable long id, @Valid @RequestBody DemandeRequest request,
            Principal actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.claim(id, request.preuve(), actor.getName()));
    }

    @PostMapping("/{id}/trouve")
    public ResponseEntity<Void> reportFound(@PathVariable long id, Principal actor) {
        service.reportFound(id, actor.getName());
        return ResponseEntity.noContent().build();
    }
}
