package db.table;

import db.DatabaseException;
import db.model.User;
import utils.PasswordUtils;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

public class UserTable {
    private final Connection connection;

    public UserTable(Connection connection) {
        this.connection = connection;
    }

    public int createUser(User user) {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO users(email, password) VALUES (?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getEmail());
            ps.setString(2, PasswordUtils.hash(user.getPassword()));

            int inserted = ps.executeUpdate();
            if (inserted < 1) {
                throw new DatabaseException("Insert failed");
            }

            try (ResultSet generatedKeys = ps.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    return generatedKeys.getInt(1);
                }
            }

            throw new DatabaseException("Can't get user id");
        } catch (SQLException e) {
            throw new DatabaseException("Can't create user: " + user, e);
        }
    }

    public Optional<User> getUserByEmail(String email) {
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM users WHERE email = ?")) {
            ps.setString(1, email);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(toUser(rs));
                }
            }

            return Optional.empty();
        } catch (SQLException e) {
            throw new DatabaseException("Can't read user by email: " + email, e);
        }
    }

    public void createUserIfNotExists(User user) {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO users(email, password)
                SELECT ?, ?
                WHERE NOT EXISTS (
                    SELECT 1
                    FROM users
                    WHERE email = ?
                )
                """)) {
            ps.setString(1, user.getEmail());
            ps.setString(2, PasswordUtils.hash(user.getPassword()));
            ps.setString(3, user.getEmail());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Can't create default user: " + user, e);
        }
    }

    private User toUser(ResultSet rs) throws SQLException {
        return new User(rs.getInt("id"), rs.getString("email"), rs.getString("password"));
    }
}
