package db.service;

import db.model.User;

import java.util.Optional;

public interface UserDatabase {
    int createUser(User user);

    Optional<User> getUserByEmail(String email);
}
