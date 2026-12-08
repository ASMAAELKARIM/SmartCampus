package ma.ensa.smartcampus.controller;

import java.util.List;
import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.dto.AccountFilter;
import ma.ensa.smartcampus.dto.AccountSummary;
import ma.ensa.smartcampus.dto.AccountStatusChange;
import ma.ensa.smartcampus.service.AccountService;
import ma.ensa.smartcampus.service.RegistrationService;
import ma.ensa.smartcampus.dto.AdministratorRequest;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/admin", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AdminController {

    private final AccountService accounts;
    private final RegistrationService registrations;

    @GetMapping("/inscriptions")
    public List<AccountSummary> registrationsReadyForReview() {
        return accounts.registrationsReadyForReview();
    }

    @GetMapping("/users")
    public List<AccountSummary> users(@ModelAttribute AccountFilter filter) {
        return accounts.listAccounts(filter);
    }

    /** SC-50 : création d'un technicien par un administrateur. */
    @PostMapping(path = "/techniciens", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AccountSummary createTechnician(@Valid @RequestBody AdministratorRequest request) {
        return registrations.createTechnician(request);
    }

    /** Techniciens actifs, pour l'assignation des incidents (SC-42). */
    @GetMapping("/techniciens")
    public List<AccountSummary> technicians() {
        return accounts.listAccounts(new AccountFilter(UserRole.TECHNICIAN, AccountStatus.ACTIF, null));
    }

    @PatchMapping(path = "/users/{id}/statut", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AccountSummary changeStatus(@PathVariable long id, @Valid @RequestBody AccountStatusChange change,
            Authentication authentication) {
        return accounts.changeStatus(id, change, authentication.getName());
    }
}
