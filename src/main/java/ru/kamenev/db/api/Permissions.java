package ru.kamenev.db.api;

public interface Permissions {
    int READ = 1;
    int WRITE = 2;
    int DELETE = 4;
    int ADMIN = 8;
    int CREATE_DB = 16;

    static int fullDbAccess() {
        return READ | WRITE | DELETE | ADMIN;
    }
}


