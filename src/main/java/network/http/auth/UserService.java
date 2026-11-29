package network.http.auth;

import db.model.User;
import db.service.UserDatabase;
import utils.PasswordUtils;

import java.util.Optional;

public class UserService {
    private final UserDatabase userDatabase;

    public UserService(UserDatabase userDatabase) {
        this.userDatabase = userDatabase;
    }

    public Optional<User> login(String email, String password) {
        Optional<User> user = userDatabase.getUserByEmail(email);

        if (user.isPresent() && password != null && PasswordUtils.verify(password, user.get().getPassword())) {
            return user;
        }

        return Optional.empty();
    }
}
