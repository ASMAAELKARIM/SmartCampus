package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import ma.ensa.smartcampus.entity.AccountStatus;
import ma.ensa.smartcampus.entity.Utilisateur;
import ma.ensa.smartcampus.repository.PasswordResetRepository;
import ma.ensa.smartcampus.repository.UserRepository;
import ma.ensa.smartcampus.service.AccountCreationService;
import ma.ensa.smartcampus.service.PasswordResetMailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:password-reset;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasswordResetIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-11-23T12:00:00Z");
    private static final String OLD = "Ancien-Pass-42";
    private static final String NEW = "Nouveau-Pass-42";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountCreationService accounts;
    @Autowired UserRepository users;
    @Autowired PasswordResetRepository resets;
    @Autowired PasswordResetMailService mail;
    @MockBean JavaMailSender smtp;
    @MockBean Clock clock;
    String email;
    Utilisateur user;

    @BeforeEach
    void setup() {
        when(clock.instant()).thenReturn(NOW);
        email = "reset-" + UUID.randomUUID() + "@usms.ac.ma";
        user = accounts.student(email, OLD, "Lina", "Test", email, "MGSI");
        user.setStatus(AccountStatus.ACTIF);
        user.setEmailVerifiedAt(NOW);
        users.saveAndFlush(user);
    }

    private ResultActions send(String route, Object body) throws Exception {
        return mvc.perform(post(route).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }

    private ResultActions ask(String address) throws Exception {
        return send("/api/mot-de-passe/oubli", Map.of("email", address));
    }

    private ResultActions login(String password) throws Exception {
        return send("/api/login", Map.of("email", email, "password", password));
    }

    /** Délivre le courriel en attente et renvoie le jeton contenu dans le lien. */
    private String deliveredToken() {
        mail.deliver(user.getId());
        var sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp, atLeastOnce()).send(sent.capture());
        var message = sent.getValue();
        assertArrayEquals(new String[]{email}, message.getTo());
        String text = message.getText();
        int start = text.indexOf("/mot-de-passe#") + "/mot-de-passe#".length();
        return text.substring(start, start + 43);
    }

    private ResultActions reset(String token, String password) throws Exception {
        return send("/api/mot-de-passe/reinitialiser", Map.of("token", token, "password", password));
    }

    @Test
    void linkChangesThePasswordOnceAndClearsItsTraces() throws Exception {
        ask(email.toUpperCase()).andExpect(status().isAccepted());
        String token = deliveredToken();
        var stored = resets.findById(user.getId()).orElseThrow();
        assertNull(stored.getEncryptedMailToken());
        assertNotEquals(token, stored.getTokenHash());

        reset(token, NEW).andExpect(status().isOk());
        login(OLD).andExpect(status().isUnauthorized());
        login(NEW).andExpect(status().isOk());
        reset(token, "Encore-Autre-42").andExpect(status().isBadRequest());
        assertTrue(resets.findById(user.getId()).isEmpty());
    }

    @Test
    void sameAnswerWhetherOrNotAnActiveAccountExists() throws Exception {
        String message = "$.message";
        var expected = "Si un compte actif correspond à cette adresse, un lien de réinitialisation vient d’être envoyé.";
        ask("inconnu-" + UUID.randomUUID() + "@usms.ac.ma").andExpect(status().isAccepted())
                .andExpect(jsonPath(message).value(expected));
        user.setStatus(AccountStatus.BLOQUE);
        users.saveAndFlush(user);
        ask(email).andExpect(status().isAccepted()).andExpect(jsonPath(message).value(expected));
        assertTrue(resets.findById(user.getId()).isEmpty());
        verify(smtp, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void linkExpiresAfterThirtyMinutes() throws Exception {
        ask(email);
        String token = deliveredToken();
        when(clock.instant()).thenReturn(NOW.plus(Duration.ofMinutes(30)));
        reset(token, NEW).andExpect(status().isBadRequest());
        login(OLD).andExpect(status().isOk());
    }

    @Test
    void repeatedRequestsAreThrottledAndANewLinkReplacesTheOldOne() throws Exception {
        ask(email);
        String first = deliveredToken();
        String hash = resets.findById(user.getId()).orElseThrow().getTokenHash();
        when(clock.instant()).thenReturn(NOW.plusSeconds(30));
        ask(email);
        assertEquals(hash, resets.findById(user.getId()).orElseThrow().getTokenHash());

        when(clock.instant()).thenReturn(NOW.plusSeconds(61));
        ask(email);
        String second = deliveredToken();
        assertNotEquals(first, second);
        reset(first, NEW).andExpect(status().isBadRequest());
        reset(second, NEW).andExpect(status().isOk());
    }

    @Test
    void resetUnlocksALockedAccountAndValidatesTheNewPassword() throws Exception {
        user.setFailedLogins(5);
        user.setLoginLockedUntil(Instant.now().plus(Duration.ofMinutes(15)));
        users.saveAndFlush(user);
        login(OLD).andExpect(status().isLocked());
        ask(email);
        String token = deliveredToken();
        reset(token, "court").andExpect(status().isBadRequest());
        reset("pas-un-jeton", NEW).andExpect(status().isBadRequest());
        reset(token, NEW).andExpect(status().isOk());
        login(NEW).andExpect(status().isOk());
    }
}
