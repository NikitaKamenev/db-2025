package ru.kamenev.db.api;

public interface UserService {
    void createUser(String username, String rawPassword);
    void setActive(String username, boolean active);

}


