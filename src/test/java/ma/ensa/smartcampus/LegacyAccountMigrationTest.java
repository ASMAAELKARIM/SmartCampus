package ma.ensa.smartcampus;

import static org.junit.jupiter.api.Assertions.*;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import ma.ensa.smartcampus.config.UserSchemaHistory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LegacyAccountMigrationTest {

    @Test
    void migrerUnSchemaSansHistoriqueConserveLeCompteEnAttente() throws Exception {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        try (var factory = fixtureDatabase(url); var session = factory.openSession()) {
            execute(session, "RUNSCRIPT FROM 'classpath:db/migration/V1__initial_users.sql'");
            execute(session, """
                    INSERT INTO users (email, password, role)
                    VALUES ('Ancien@USMS.AC.MA', 'hachage-existant', 'ADMIN')
                    """);
            var flyway = Flyway.configure().dataSource(url, "sa", "").baselineOnMigrate(true).load();
            assertEquals(12, flyway.migrate().migrationsExecuted);
            assertEquals(0, flyway.migrate().migrationsExecuted);

            var row = session.createNativeQuery("""
                    SELECT id, email, password, role, status, created_at, matricule FROM users
                    """, Object[].class).getSingleResult();
            assertArrayEquals(new Object[]{1L, "ancien@usms.ac.ma", "hachage-existant", "ADMIN",
                    "EN_ATTENTE", null, null}, row);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reunitLesDeuxHistoriquesSansPerdreLesComptesNiLesSalles(boolean avecHistorique) throws Exception {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        try (var factory = fixtureDatabase(url); var session = factory.openSession()) {
            if (avecHistorique) {
                Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/legacy-rooms")
                        .target("2").load().migrate();
            } else {
                execute(session, "RUNSCRIPT FROM 'classpath:db/legacy-rooms/V1__create_users.sql'");
                execute(session, "RUNSCRIPT FROM 'classpath:db/legacy-rooms/V2__create_rooms.sql'");
            }
            execute(session, """
                    INSERT INTO users(type_utilisateur, nom, prenom, email, mdp_hash, cne, filiere, cin)
                    VALUES ('ETUDIANT','Nom','Prénom','Test@USMS.AC.MA','hash-origine','CNE1','GI','CIN1')
                    """);
            execute(session, "INSERT INTO rooms(nom, capacite) VALUES ('Amphi', 35)");
            execute(session, """
                    INSERT INTO users(type_utilisateur, nom, prenom, email, mdp_hash, matricule)
                    VALUES ('PROFESSEUR','Nom','Prénom','prof@usms.ac.ma','hash-prof','M1')
                    """);
            execute(session, "INSERT INTO room_equipements VALUES (1, 'TABLEAU')");
            var config = Flyway.configure().dataSource(url, "sa", "").baselineOnMigrate(true);
            new UserSchemaHistory().customize(config);
            config.load().migrate();
            var restart = Flyway.configure().dataSource(url, "sa", "");
            new UserSchemaHistory().customize(restart);
            assertEquals(0, restart.load().migrate().migrationsExecuted);
            var student = session.createNativeQuery("""
                    SELECT id, role, status, password, email, cin FROM users WHERE id = 1
                    """, Object[].class).getSingleResult();
            assertArrayEquals(new Object[]{1L, "STUDENT", "EN_ATTENTE", "hash-origine", "test@usms.ac.ma", "CIN1"}, student);
            var teacher = session.createNativeQuery("""
                    SELECT role, status, matricule, departement FROM users WHERE id = 2
                    """, Object[].class).getSingleResult();
            assertArrayEquals(new Object[]{"TEACHER", "EN_ATTENTE", "M1", null}, teacher);
            var room = session.createNativeQuery("""
                    SELECT nom, type_equipement FROM rooms JOIN room_equipements ON id=room_id
                    """, Object[].class).getSingleResult();
            assertArrayEquals(new Object[]{"Amphi", "TABLEAU"}, room);
        }
    }

    private SessionFactory fixtureDatabase(String url) {
        var config = new Configuration();
        config.getProperties().put("hibernate.connection.datasource", Flyway.configure().dataSource(url, "sa", "").getDataSource());
        return config.buildSessionFactory();
    }

    private void execute(Session session, String statement) {
        session.getTransaction().begin();
        session.createNativeMutationQuery(statement).executeUpdate();
        session.getTransaction().commit();
    }
}
