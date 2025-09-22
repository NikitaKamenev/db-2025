package ru.kamenev.db.user;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import ru.kamenev.db.meta.MetaStoreService;
import ru.kamenev.db.api.UserService;

import java.util.*;

@Service
public class InMemoryUserService implements UserDetailsService, UserService {
    private final Map<String, UserRecord> users = new HashMap<>();
    private final PasswordEncoder encoder;
    private final MetaStoreService meta;

    public InMemoryUserService(PasswordEncoder encoder,
                               @Value("${app.bootstrap.admin.username:admin}") String adminUsername,
                               @Value("${app.bootstrap.admin.password:admin}") String adminPassword,
                               MetaStoreService metaStore) {
        this.encoder = encoder;
        this.meta = metaStore;
        loadFromMeta();
        users.putIfAbsent(adminUsername, new UserRecord(adminUsername, encoder.encode(adminPassword), true, Set.of("ROLE_SUPER_ADMIN")));
        persist();
    }

    public void createUser(String username, String rawPassword, boolean active, Set<String> roles) {
        users.put(username, new UserRecord(username, encoder.encode(rawPassword), active, roles));
        persist();
    }

    @Override
    public void createUser(String username, String rawPassword) {
        createUser(username, rawPassword, true, Set.of());
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserRecord rec = users.get(username);
        if (rec == null) throw new UsernameNotFoundException("User not found");
        List<SimpleGrantedAuthority> auths = rec.roles().stream().map(SimpleGrantedAuthority::new).toList();
        return User.builder()
                .username(rec.username())
                .password(rec.passwordHash())
                .authorities(auths)
                .disabled(!rec.active())
                .build();
    }

    public record UserRecord(String username, String passwordHash, boolean active, Set<String> roles) {}

    @Override
    public void setActive(String username, boolean active) {
        UserRecord rec = users.get(username);
        if (rec == null) return;
        users.put(username, new UserRecord(rec.username(), rec.passwordHash(), active, rec.roles()));
        persist();
    }

    private void loadFromMeta() {
        UsersSnapshot snapshot = meta.getJson("users", UsersSnapshot.class);
        if (snapshot != null) {
            users.clear();
            for (UserDto u : snapshot.users) {
                users.put(u.username, new UserRecord(u.username, u.passwordHash, u.active, new HashSet<>(u.roles)));
            }
        }
    }

    private void persist() {
        List<UserDto> list = users.values().stream()
                .map(r -> new UserDto(r.username(), r.passwordHash(), r.active(), new ArrayList<>(r.roles())))
                .toList();
        meta.putJson("users", new UsersSnapshot(list));
    }

    public record UsersSnapshot(List<UserDto> users) {}
    public record UserDto(String username, String passwordHash, boolean active, List<String> roles) {}
}


