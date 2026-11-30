package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import ma.ensa.smartcampus.controller.AuthController;
import ma.ensa.smartcampus.controller.StatusController;
import ma.ensa.smartcampus.dto.LoginRequest;
import ma.ensa.smartcampus.dto.LoginResponse;
import ma.ensa.smartcampus.entity.UserRole;
import ma.ensa.smartcampus.service.AccountService;
import ma.ensa.smartcampus.service.LoginService;
import ma.ensa.smartcampus.service.DatabaseHealthService;
import ma.ensa.smartcampus.repository.UserRepository;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class ApiControllersTest {

    @Test
    void healthRetourneUP() {
        assertEquals("UP", new StatusController(null).health().status());
    }

    @Test
    void sondesDistinguentDisponibiliteDeLaBaseEtVivacite() throws Exception {
        var users = Mockito.mock(UserRepository.class);
        var mvc = MockMvcBuilders.standaloneSetup(new StatusController(new DatabaseHealthService(users))).build();
        when(users.ping()).thenReturn(1);
        mvc.perform(get("/api/health/ready")).andExpect(status().isOk()).andExpect(jsonPath("$.database").value("UP"));
        mvc.perform(get("/api/db")).andExpect(status().isOk()).andExpect(jsonPath("$.result").value(1));

        when(users.ping()).thenThrow(new DataAccessResourceFailureException("Base indisponible"));
        mvc.perform(get("/api/health/ready")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.database").value("DOWN"));
        mvc.perform(get("/api/db")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.database").value("DOWN"));
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void loginRetourneLaReponseDuService() {
        LoginService loginService = Mockito.mock(LoginService.class);
        var controller = new AuthController(loginService, Mockito.mock(AccountService.class));
        var request = new LoginRequest("etudiant@usms.ac.ma", "secret");
        var expected = new LoginResponse(true, "token", UserRole.STUDENT);
        when(loginService.login(request.email(), request.password())).thenReturn(expected);

        assertEquals(expected, controller.login(request));
    }
}
