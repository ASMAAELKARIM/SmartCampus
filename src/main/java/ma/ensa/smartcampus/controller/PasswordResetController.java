package ma.ensa.smartcampus.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.ApiMessage;
import ma.ensa.smartcampus.dto.PasswordResetCompletion;
import ma.ensa.smartcampus.dto.PasswordResetRequest;
import ma.ensa.smartcampus.service.PasswordResetService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/mot-de-passe", produces = MediaType.APPLICATION_JSON_VALUE)
public class PasswordResetController {
    private final PasswordResetService resets;

    @PostMapping(path = "/oubli", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiMessage request(@Valid @RequestBody PasswordResetRequest request) {
        resets.request(request.email());
        return new ApiMessage(true,
                "Si un compte actif correspond à cette adresse, un lien de réinitialisation vient d’être envoyé.");
    }

    @PostMapping(path = "/reinitialiser", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiMessage complete(@Valid @RequestBody PasswordResetCompletion request) {
        resets.complete(request.token(), request.password());
        return new ApiMessage(true, "Mot de passe modifié. Vous pouvez vous connecter.");
    }
}
