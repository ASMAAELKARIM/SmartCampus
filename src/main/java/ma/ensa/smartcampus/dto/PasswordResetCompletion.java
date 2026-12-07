package ma.ensa.smartcampus.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PasswordResetCompletion(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}", message = "Lien invalide ou expiré.") String token,
        @NotBlank @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caractères.")
        String password) {}
