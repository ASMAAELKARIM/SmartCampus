package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.AccountSummary;
import ma.ensa.smartcampus.dto.AdministratorRequest;
import ma.ensa.smartcampus.service.RegistrationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/superadmin/administrateurs", produces = MediaType.APPLICATION_JSON_VALUE)
public class SuperAdminController {
    private final RegistrationService registrations;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AccountSummary create(@Valid @RequestBody AdministratorRequest request) {
        return registrations.createAdministrator(request);
    }
}
