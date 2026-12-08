package ma.ensa.smartcampus.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        for (String path : new String[]{"/", "/admin", "/salles", "/connexion", "/inscription", "/inscription.html",
                "/mot-de-passe", "/accueil", "/mes-reservations", "/signalements", "/interventions", "/admin/incidents", "/objets", "/admin/objets", "/admin/inscriptions", "/admin/comptes",
                "/admin/reservations"}) {
            registry.addViewController(path).setViewName("forward:/index.html");
        }
    }
}
