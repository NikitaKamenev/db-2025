package ru.kamenev.db.access;

import org.springframework.stereotype.Service;
import ru.kamenev.db.api.AccessService;
import ru.kamenev.db.meta.MetaStoreService;

import java.util.*;

@Service
public class DbAccessService implements AccessService {
    public static final int PERM_READ = 1;
    public static final int PERM_WRITE = 2;
    public static final int PERM_DELETE = 4;
    public static final int PERM_ADMIN = 8;

    private final Map<String, Map<String, Integer>> userDbPermissions = new HashMap<>();
    private final Map<String, Integer> userGlobalPermissions = new HashMap<>();
    private final MetaStoreService meta;

    public DbAccessService(MetaStoreService meta) {
        this.meta = meta;
        load();
    }

    @Override
    public void grant(String username, String dbId, int mask) {
        if ("_global".equals(dbId)) {
            userGlobalPermissions.put(username, mask);
        } else {
            userDbPermissions.computeIfAbsent(username, k -> new HashMap<>()).put(dbId, mask);
        }
        persist();
    }

    @Override
    public void revoke(String username, String dbId) {
        if ("_global".equals(dbId)) {
            userGlobalPermissions.remove(username);
        } else {
            Map<String, Integer> map = userDbPermissions.get(username);
            if (map != null) map.remove(dbId);
        }
        persist();
    }

    public int getPermissions(String username, String dbId) {
        return userDbPermissions.getOrDefault(username, Map.of()).getOrDefault(dbId, 0);
    }

    @Override
    public boolean has(String username, String dbId, int bit) {
        int mask = getPermissions(username, dbId);
        return (mask & bit) == bit;
    }

    public boolean hasGlobal(String username, int bit) {
        int mask = userGlobalPermissions.getOrDefault(username, 0);
        return (mask & bit) == bit;
    }

    public Map<String, Integer> listForUser(String username) {
        return Collections.unmodifiableMap(userDbPermissions.getOrDefault(username, Map.of()));
    }

    private record GlobalPerms(Map<String,Integer> global) {}
    private record DbPerms(Map<String,Map<String,Integer>> db) {}

    private void load() {
        GlobalPerms globalPerms = meta.getJson("access.global", GlobalPerms.class);
        if (globalPerms != null) {
            userGlobalPermissions.clear();
            userGlobalPermissions.putAll(globalPerms.global);
        }
        DbPerms dbPerms = meta.getJson("access.db", DbPerms.class);
        if (dbPerms != null) {
            userDbPermissions.clear();
            userDbPermissions.putAll(dbPerms.db);
        }
    }

    private void persist() {
        meta.putJson("access.global", new GlobalPerms(new HashMap<>(userGlobalPermissions)));
        meta.putJson("access.db", new DbPerms(new HashMap<>(userDbPermissions)));
    }
}


