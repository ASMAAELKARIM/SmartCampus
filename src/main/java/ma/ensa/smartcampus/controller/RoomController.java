package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.time.LocalDate;
import ma.ensa.smartcampus.dto.RoomScheduleSlot;
import ma.ensa.smartcampus.service.RoomScheduleService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import ma.ensa.smartcampus.dto.RoomRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.RoomDetails;
import ma.ensa.smartcampus.dto.RoomFilter;
import ma.ensa.smartcampus.service.RoomService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/salles", produces = MediaType.APPLICATION_JSON_VALUE)
public class RoomController {
    private final RoomService rooms;
    private final RoomScheduleService schedules;
    private final ma.ensa.smartcampus.service.BookingPolicy policy;
    private final ma.ensa.smartcampus.service.IncidentService incidents;

    @GetMapping("/{id}/emploi-du-temps")
    public List<RoomScheduleSlot> schedule(@PathVariable long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return schedules.forDay(id, date);
    }

    @GetMapping
    public List<RoomDetails> list(@Valid @ModelAttribute RoomFilter filter, jakarta.servlet.http.HttpServletRequest request) {
        return incidents.withOpenIncidents(
                rooms.search(filter, policy.teacherMayReplaceStudents(request.isUserInRole("TEACHER"), filter.debut())));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RoomDetails> create(@Valid @RequestBody RoomRequest request) {
        var room = rooms.details(rooms.createRoom(request));
        var location = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}").buildAndExpand(room.id()).toUri();
        return ResponseEntity.created(location).body(room);
    }

    @PutMapping(path = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public RoomDetails update(@PathVariable long id, @Valid @RequestBody RoomRequest request) {
        return rooms.details(rooms.updateRoom(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        rooms.deleteRoom(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    public RoomDetails detail(@PathVariable long id) {
        return incidents.withOpenIncidents(List.of(rooms.getDetails(id))).get(0);
    }
}
