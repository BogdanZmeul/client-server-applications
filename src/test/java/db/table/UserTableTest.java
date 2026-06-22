package db.table;

import db.DatabaseException;
import db.model.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import utils.PasswordUtils;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserTableTest {
    @TempDir
    Path tempDir;

    private Connection connection;
    private UserTable userTable;

    @BeforeEach
    void start() throws Exception {
        connection = DriverManager.getConnection("jdbc:sqlite:" + tempDir.resolve("user-table.db"));
        connection.createStatement().execute("""
                CREATE TABLE users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    email VARCHAR(100) NOT NULL UNIQUE,
                    password VARCHAR(100) NOT NULL
                )
                """);
        userTable = new UserTable(connection);
    }

    @AfterEach
    void close() throws Exception {
        connection.close();
    }

    @Test
    void shouldStoreHashedPassword() {
        int id = userTable.createUser(new User("user@example.com", "password"));

        User user = userTable.getUserByEmail("user@example.com").orElseThrow();

        assertEquals(id, user.getId());
        assertNotEquals("password", user.getPassword());
        assertTrue(PasswordUtils.verify("password", user.getPassword()));
    }

    @Test
    void shouldReturnEmptyWhenUserDoesNotExist() {
        assertFalse(userTable.getUserByEmail("unknown@example.com").isPresent());
    }

    @Test
    void shouldThrowExceptionWhenEmailAlreadyExists() {
        userTable.createUser(new User("user@example.com", "password"));

        assertThrows(DatabaseException.class,
                () -> userTable.createUser(new User("user@example.com", "new password")));
    }

    @Test
    void shouldCreateUserIfNotExists() {
        userTable.createUserIfNotExists(new User("admin@example.com", "password"));

        User user = userTable.getUserByEmail("admin@example.com").orElseThrow();

        assertEquals("admin@example.com", user.getEmail());
        assertTrue(PasswordUtils.verify("password", user.getPassword()));
    }

    @Test
    void shouldNotCreateUserIfAlreadyExists() {
        userTable.createUserIfNotExists(new User("admin@example.com", "password"));
        User firstUser = userTable.getUserByEmail("admin@example.com").orElseThrow();

        userTable.createUserIfNotExists(new User("admin@example.com", "new password"));
        User secondUser = userTable.getUserByEmail("admin@example.com").orElseThrow();

        assertEquals(firstUser.getId(), secondUser.getId());
        assertTrue(PasswordUtils.verify("password", secondUser.getPassword()));
        assertFalse(PasswordUtils.verify("new password", secondUser.getPassword()));
    }
}
