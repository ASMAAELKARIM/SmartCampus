package ma.ensa.smartcampus.config;

import ma.ensa.smartcampus.service.AccountCreationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SuperAdminConfig {
    @Bean
    CommandLineRunner bootstrapSuperAdmin(AccountCreationService accounts,
            @Value("${app.super-admin.bootstrap-password:}") String password) {
        return args -> accounts.bootstrapSuperAdmin(password);
    }
}
