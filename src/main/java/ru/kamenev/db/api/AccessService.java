package ru.kamenev.db.api;

public interface AccessService {
    void grant(String username, String dbId, int permissionsMask);
    void revoke(String username, String dbId);
    boolean has(String username, String dbId, int permissionBit);
}


