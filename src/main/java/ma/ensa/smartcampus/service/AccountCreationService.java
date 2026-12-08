package ma.ensa.smartcampus.service;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import ma.ensa.smartcampus.entity.SuperAdministrateur;
import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Administrateur;
import ma.ensa.smartcampus.entity.Enseignant;
import ma.ensa.smartcampus.entity.Etudiant;
import ma.ensa.smartcampus.entity.Technicien;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccountCreationService {

    public static final String SUPER_ADMIN_EMAIL = "superadmin@usms.ac.ma";
    private final PasswordEncoder encoder;
    private final UserRepository users;

    public Etudiant student(String email, String password, String firstName, String lastName,
            String cne, String filiere) {
        var user = new Etudiant();
        user.setCne(required(cne));
        user.setFiliere(required(filiere));
        initialize(user, email, password, firstName, lastName);
        return user;
    }

    public Enseignant teacher(String email, String password, String firstName, String lastName,
            String matricule, String departement) {
        var user = new Enseignant();
        user.setMatricule(required(matricule));
        user.setDepartement(required(departement));
        initialize(user, email, password, firstName, lastName);
        return user;
    }

    public Administrateur administrator(String email, String password, String firstName, String lastName) {
        var user = new Administrateur();
        initialize(user, email, password, firstName, lastName);
        return user;
    }

    public Technicien technician(String email, String password, String firstName, String lastName) {
        var user = new Technicien();
        initialize(user, email, password, firstName, lastName);
        return user;
    }

    private void initialize(Utilisateur user, String email, String password, String firstName, String lastName) {
        user.setEmail(AccountService.normalizeEmail(required(email)));
        user.setFirstName(required(firstName));
        user.setLastName(required(lastName));
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Le mot de passe est obligatoire.");
        }
        user.setPasswordHash(encoder.encode(password));
        user.setCreatedAt(Instant.now());
    }

    private String required(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Les informations du compte doivent être renseignées.");
        }
        return value.strip();
    }

    public void bootstrapSuperAdmin(String password) {
        if (hasSuperAdmin() || password.isEmpty()) return;
        if (users.existsByEmail(SUPER_ADMIN_EMAIL)) {
            throw new IllegalStateException("L’adresse réservée au super administrateur est déjà utilisée.");
        }
        if (password.isBlank() || password.length() < 16 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("SUPER_ADMIN_PASSWORD doit contenir au moins 16 caractères et au plus 72 octets.");
        }
        var root = new SuperAdministrateur();
        initialize(root, SUPER_ADMIN_EMAIL, password, "Super", "Administrateur");
        root.setStatus(AccountStatus.ACTIF);
        try {
            users.saveAndFlush(root);
        } catch (DataIntegrityViolationException conflict) {
            if (!hasSuperAdmin()) throw conflict;
        }
    }

    private boolean hasSuperAdmin() {
        return users.findTypeByEmailAndStatus(SUPER_ADMIN_EMAIL, AccountStatus.ACTIF)
                .filter(SuperAdministrateur.class::equals).isPresent();
    }

    public void createDemoAccounts(String password) {
        seedActive(student("etudiant@usms.ac.ma", password, "Étudiant", "Démo", "DEMO-CNE", "MGSI"));
        seedActive(teacher("enseignant@usms.ac.ma", password, "Enseignant", "Démo", "DEMO-MAT", "Informatique"));
    }

    private void seedActive(Utilisateur user) {
        if (users.existsByEmail(user.getEmail())) {
            return;
        }
        user.setStatus(AccountStatus.ACTIF);
        try {
            users.save(user);
        } catch (DataIntegrityViolationException ex) {
            if (!users.existsByEmail(user.getEmail())) {
                throw ex;
            }
        }
    }
}
