package com.plab.backend.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class UserServiceTest {

    @Autowired
    private UserService userService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void emptyIdsReturnAnEmptyMap() {
        assertThat(userService.findNamesByIds(List.of())).isEmpty();
    }

    @Test
    void returnsOnlyExistingUsersKeyedById() {
        long first = insertUser("First administrator");
        long second = insertUser("Second administrator");

        assertThat(userService.findNamesByIds(List.of(second, Long.MAX_VALUE, first, second)))
                .hasSize(2)
                .containsEntry(first, new UserService.UserName(first, "First administrator"))
                .containsEntry(second, new UserService.UserName(second, "Second administrator"));
    }

    private long insertUser(String name) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, 'ADMIN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, email, UUID.randomUUID().toString(), name);
        return jdbc.queryForObject("SELECT user_id FROM users WHERE email = ?", Long.class, email);
    }
}
