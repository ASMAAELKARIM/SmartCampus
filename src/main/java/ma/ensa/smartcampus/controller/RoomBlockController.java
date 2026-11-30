package ma.ensa.smartcampus.controller;

import java.security.Principal;
import java.util.List;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.RoomBlockDetails;
import ma.ensa.smartcampus.dto.RoomBlockRequest;
import ma.ensa.smartcampus.service.RoomBlockService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/admin/salles/{roomId}/blocages", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class RoomBlockController {
    private final RoomBlockService blocks;

    @GetMapping
    public List<RoomBlockDetails> list(@PathVariable long roomId) {
        return blocks.upcoming(roomId);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public RoomBlockDetails create(@PathVariable long roomId, @RequestBody @Valid RoomBlockRequest request, Principal actor) {
        return blocks.create(roomId, request, actor.getName());
    }

    @DeleteMapping("/{blockId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void release(@PathVariable long roomId, @PathVariable long blockId, Principal actor) {
        blocks.release(roomId, blockId, actor.getName());
    }
}
