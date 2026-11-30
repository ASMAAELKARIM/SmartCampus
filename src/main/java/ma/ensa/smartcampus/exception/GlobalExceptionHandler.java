package ma.ensa.smartcampus.exception;

import java.util.Objects;
import ma.ensa.smartcampus.dto.ApiMessage;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AccountDecisionException.class)
    public ResponseEntity<ApiMessage> decisionConflict(AccountDecisionException exception) {
        return ResponseEntity.status(exception.getStatus()).body(new ApiMessage(false, exception.getMessage()));
    }

    @ExceptionHandler(InvalidRegistrationException.class)
    public ResponseEntity<ApiMessage> invalidRegistration(InvalidRegistrationException exception) {
        return ResponseEntity.badRequest().body(new ApiMessage(false, exception.getMessage()));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiMessage> invalidCredentials() {
        return ResponseEntity.status(401).body(new ApiMessage(false, "Identifiants invalides."));
    }

    @ExceptionHandler(LockedException.class)
    public ResponseEntity<ApiMessage> locked() {
        return ResponseEntity.status(423).body(new ApiMessage(false, "Compte temporairement verrouillé."));
    }

    @ExceptionHandler(LoginLimitExceededException.class)
    public ResponseEntity<ApiMessage> tooManyAttempts() {
        return ResponseEntity.status(429).body(new ApiMessage(false, "Trop de tentatives, réessayez plus tard."));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiMessage> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(erreur -> erreur.getDefaultMessage())
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("Requête invalide.");
        return ResponseEntity.badRequest().body(new ApiMessage(false, message));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiMessage> handleUnreadable() {
        return ResponseEntity.badRequest().body(new ApiMessage(false, "Requête invalide."));
    }

    @ExceptionHandler(RequeteInvalideException.class)
    public ResponseEntity<ApiMessage> handleRequeteInvalide(RequeteInvalideException exception) {
        return ResponseEntity.badRequest().body(new ApiMessage(false, exception.getMessage()));
    }

    @ExceptionHandler(RessourceIntrouvableException.class)
    public ResponseEntity<ApiMessage> handleRessourceIntrouvable(RessourceIntrouvableException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiMessage(false, exception.getMessage()));
    }

    @ExceptionHandler(ConflitException.class)
    public ResponseEntity<ApiMessage> handleConflit(ConflitException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiMessage(false, exception.getMessage()));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiMessage> handlePersistence(DataAccessException exception) {
        LOG.error("Erreur de persistance", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiMessage(false, "Erreur de base de données, réessayez plus tard."));
    }
}
