package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.*;
import ma.ensa.smartcampus.exception.DuplicateRegistrationException;
import ma.ensa.smartcampus.service.RegistrationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/inscriptions", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class RegistrationController {
    private static final ApiMessage RECEIVED = new ApiMessage(true,
            "Si votre demande peut être traitée, vous recevrez un lien à votre adresse institutionnelle.");
    private final RegistrationService registrations;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiMessage register(@Valid @RequestBody RegistrationRequest request) {
        registrations.register(request);
        return RECEIVED;
    }

    @ExceptionHandler(DuplicateRegistrationException.class)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiMessage duplicateRegistration() {
        return RECEIVED;
    }

    @PostMapping(path = "/email/renvoyer", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiMessage resend(@Valid @RequestBody LoginRequest request) {
        registrations.resend(request);
        return RECEIVED;
    }

    @PostMapping(path = "/email/confirmer", consumes = MediaType.APPLICATION_JSON_VALUE)
    public MfaSetup confirmEmail(@Valid @RequestBody EmailConfirmation request) {
        return registrations.confirmEmail(request);
    }

    @PostMapping(path = "/mfa/activer", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiMessage activate(@Valid @RequestBody MfaActivation request) {
        registrations.activate(request);
        return new ApiMessage(true, "Dossier complet. Votre inscription est en attente de la décision administrative.");
    }
}
