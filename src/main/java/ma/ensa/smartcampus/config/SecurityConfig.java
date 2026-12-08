package ma.ensa.smartcampus.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import ma.ensa.smartcampus.dto.ApiMessage;
import org.springframework.http.HttpHeaders;
import java.util.List;
import ma.ensa.smartcampus.auth.JwtFilter;
import ma.ensa.smartcampus.auth.JwtService;
import ma.ensa.smartcampus.service.AccountService;
import org.springframework.http.HttpMethod;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, AccountService accounts,
            ObjectMapper json) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/login", "/api/health", "/api/health/ready").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/admin", "/salles", "/connexion", "/inscription",
                                "/inscription.html", "/mot-de-passe", "/accueil", "/mes-reservations", "/signalements", "/interventions", "/admin/incidents", "/objets", "/admin/objets",
                                "/admin/inscriptions", "/admin/comptes", "/admin/reservations", "/assets/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/inscriptions", "/api/inscriptions/email/renvoyer",
                                "/api/inscriptions/email/confirmer", "/api/inscriptions/mfa/activer",
                                "/api/mot-de-passe/oubli", "/api/mot-de-passe/reinitialiser").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/salles", "/api/salles/**").authenticated()
                        .requestMatchers(HttpMethod.HEAD, "/api/salles", "/api/salles/**").authenticated()
                        .requestMatchers("/api/salles", "/api/salles/**").hasAnyRole("ADMIN", "SUPERADMIN")
                        .requestMatchers("/api/reservations", "/api/reservations/**").hasAnyRole("STUDENT", "TEACHER")
                        .requestMatchers("/api/technicien/**").hasRole("TECHNICIAN")
                        .requestMatchers("/api/superadmin/**").hasRole("SUPERADMIN")
                        .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "SUPERADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(401);
                            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            json.writeValue(response.getOutputStream(), new ApiMessage(false, "Authentification requise."));
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            json.writeValue(response.getOutputStream(), new ApiMessage(false, "Accès refusé."));
                        }))
                .addFilterBefore(new JwtFilter(jwtService, accounts), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:http://localhost:5173}") String originesAutorisees) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(originesAutorisees.split(","))
                .map(String::trim)
                .filter(origine -> !origine.isEmpty())
                .toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
