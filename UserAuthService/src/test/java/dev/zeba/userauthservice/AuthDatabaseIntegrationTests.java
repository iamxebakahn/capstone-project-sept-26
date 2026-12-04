package dev.zeba.userauthservice;

import dev.zeba.userauthservice.Service.AuthService;
import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import dev.zeba.userauthservice.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = UserAuthServiceApplication.class)
@ActiveProfiles("test")
public class AuthDatabaseIntegrationTests {
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;

    @Value("${spring.datasource.url}")
    private String databaseUrl;

    @BeforeEach
    void emptyTheTestSchema() {
        assertThat(databaseUrl).as("this test deletes every user, so it must use the test schema").contains("_test");
        userRepository.deleteAll();
    }

    @Test
    void signup_storesAHashedPasswordAndTheUserRole() {
        authService.signup("zeba@x.com", "password1");

        User saved = userRepository.findByEmail("zeba@x.com").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(saved.getPasswordHash()).isNotEqualTo("password1").startsWith("$2");   // a real BCrypt hash
    }

    @Test
    void signup_sameEmailTwice_secondOneIsRefusedAndOnlyOneRowExists() {
        assertThat(authService.signup("zeba@x.com", "password1")).isNotNull();

        assertThat(authService.signup("zeba@x.com", "password2")).isNull();

        assertThat(userRepository.findAll()).hasSize(1);
    }

    @Test
    void signup_sameEmailInADifferentCase_countsAsTheSameAccount() {
        authService.signup("Zeba@x.com", "password1");

        assertThat(authService.signup("zeba@x.com", "password1")).isNull();
        assertThat(userRepository.findAll()).hasSize(1);
    }

    @Test
    void login_worksWhateverCaseTheEmailIsTypedIn() {
        authService.signup("Zeba@x.com", "password1");

        assertThat(authService.login("ZEBA@X.COM", "password1")).isNotNull();
    }

    @Test
    void signup_manyPeopleWithTheSameEmailAtTheSameMoment_exactlyOneWinsAndNobodyCrashes() throws Exception {
        int people = 8;
        ExecutorService pool = Executors.newFixedThreadPool(people);
        CyclicBarrier startTogether = new CyclicBarrier(people);   // everyone waits here, then all go at once

        List<Future<User>> attempts = new ArrayList<>();
        for (int i = 0; i < people; i++) {
            attempts.add(pool.submit(() -> {
                startTogether.await();
                return authService.signup("race@x.com", "password1");
            }));
        }

        int winners = 0;
        List<Throwable> crashes = new ArrayList<>();
        for (Future<User> attempt : attempts) {
            try {
                if (attempt.get() != null) winners++;
            } catch (ExecutionException e) {
                crashes.add(e.getCause());
            }
        }
        pool.shutdown();

        assertThat(crashes).as("nobody should get an exception, they should get a clean 'already taken'").isEmpty();
        assertThat(winners).isEqualTo(1);
        assertThat(userRepository.findAll()).hasSize(1);
    }
}