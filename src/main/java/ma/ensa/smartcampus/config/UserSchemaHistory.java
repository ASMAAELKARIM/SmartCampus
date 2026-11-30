package ma.ensa.smartcampus.config;

import java.util.Set;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.hibernate.cfg.Configuration;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.stereotype.Component;

@Component
public class UserSchemaHistory implements FlywayConfigurationCustomizer {
    private static final Set<String> LEGACY_SCRIPTS = Set.of(
            "V1__create_users.sql", "V2__create_rooms.sql", "V2_1__align_user_accounts.sql");

    @Override
    public void customize(FluentConfiguration config) {
        var applied = config.load().info().applied();
        boolean versioned = false;
        for (var migration : applied) {
            if (LEGACY_SCRIPTS.contains(migration.getScript())) {
                useLegacyScripts(config);
                return;
            }
            if (!migration.getType().isBaseline()) {
                versioned = true;
            }
        }
        if (versioned) {
            return;
        }

        // Before Flyway has a versioned history the application's JPA model cannot be loaded yet.
        var metadata = new Configuration();
        metadata.getProperties().put("hibernate.connection.datasource", config.getDataSource());
        try (var factory = metadata.buildSessionFactory(); var session = factory.openSession()) {
            var legacy = session.createNativeQuery("""
                    select count(*) from information_schema.columns
                    where lower(table_schema) = lower(current_schema) and lower(table_name) = 'users'
                      and lower(column_name) = 'type_utilisateur'
                    """, Long.class).getSingleResult();
            if (legacy > 0) {
                useLegacyScripts(config);
                var roomTables = session.createNativeQuery("""
                        select count(*) from information_schema.tables
                        where lower(table_schema) = lower(current_schema)
                          and lower(table_name) in ('rooms', 'room_equipements')
                        """, Long.class).getSingleResult();
                if (applied.length == 0 && roomTables == 2) {
                    config.baselineVersion("2");
                }
            }
        }
    }

    private void useLegacyScripts(FluentConfiguration config) {
        config.locations("classpath:db/legacy-rooms", "classpath:db/migration/shared");
    }
}
