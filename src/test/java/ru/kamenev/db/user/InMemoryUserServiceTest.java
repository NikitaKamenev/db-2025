package ru.kamenev.db.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import ru.kamenev.db.meta.MetaStoreService;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InMemoryUserServiceTest {

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private MetaStoreService metaStoreService;

    private InMemoryUserService userService;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        when(passwordEncoder.encode(anyString())).thenAnswer(invocation -> "encoded_" + invocation.getArgument(0));
        
        userService = new InMemoryUserService(
                passwordEncoder,
                "admin",
                "admin123",
                metaStoreService
        );
    }

    @Test
    void createUser_WithUsernameAndPassword_ShouldCreateUserSuccessfully() {
        // Act
        userService.createUser("testuser", "password123");

        // Assert
        UserDetails userDetails = userService.loadUserByUsername("testuser");
        assertNotNull(userDetails);
        assertEquals("testuser", userDetails.getUsername());
        assertEquals("encoded_password123", userDetails.getPassword());
        assertTrue(userDetails.isEnabled());
        assertTrue(userDetails.getAuthorities().isEmpty());
        
        verify(passwordEncoder).encode("password123");
        verify(metaStoreService, atLeast(1)).putJson(eq("users"), any());
    }

    @Test
    void createUser_WithFullParameters_ShouldCreateUserWithRoles() {
        // Act
        userService.createUser("testuser", "password123", true, Set.of("ROLE_USER", "ROLE_ADMIN"));

        // Assert
        UserDetails userDetails = userService.loadUserByUsername("testuser");
        assertNotNull(userDetails);
        assertEquals("testuser", userDetails.getUsername());
        assertEquals("encoded_password123", userDetails.getPassword());
        assertTrue(userDetails.isEnabled());
        assertEquals(2, userDetails.getAuthorities().size());
        assertTrue(userDetails.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("ROLE_USER")));
        assertTrue(userDetails.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("ROLE_ADMIN")));
    }

    @Test
    void createUser_WithInactiveUser_ShouldCreateDisabledUser() {
        // Act
        userService.createUser("testuser", "password123", false, Set.of("ROLE_USER"));

        // Assert
        UserDetails userDetails = userService.loadUserByUsername("testuser");
        assertNotNull(userDetails);
        assertFalse(userDetails.isEnabled());
    }

    @Test
    void loadUserByUsername_WithExistingUser_ShouldReturnUserDetails() {
        // Arrange
        userService.createUser("testuser", "password123");

        // Act
        UserDetails userDetails = userService.loadUserByUsername("testuser");

        // Assert
        assertNotNull(userDetails);
        assertEquals("testuser", userDetails.getUsername());
        assertEquals("encoded_password123", userDetails.getPassword());
    }

    @Test
    void loadUserByUsername_WithNonExistingUser_ShouldThrowException() {
        // Act & Assert
        assertThrows(UsernameNotFoundException.class, () -> {
            userService.loadUserByUsername("nonexistent");
        });
    }

    @Test
    void setActive_WithExistingUser_ShouldUpdateUserStatus() {
        // Arrange
        userService.createUser("testuser", "password123", true, Set.of("ROLE_USER"));

        // Act
        userService.setActive("testuser", false);

        // Assert
        UserDetails userDetails = userService.loadUserByUsername("testuser");
        assertFalse(userDetails.isEnabled());
        verify(metaStoreService, atLeast(1)).putJson(eq("users"), any());
    }

    @Test
    void setActive_WithNonExistingUser_ShouldNotThrowException() {
        // Act & Assert
        assertDoesNotThrow(() -> {
            userService.setActive("nonexistent", false);
        });
    }

    @Test
    void constructor_ShouldCreateAdminUser() {
        // Act
        UserDetails adminUser = userService.loadUserByUsername("admin");

        // Assert
        assertNotNull(adminUser);
        assertEquals("admin", adminUser.getUsername());
        assertEquals("encoded_admin123", adminUser.getPassword());
        assertTrue(adminUser.isEnabled());
        assertTrue(adminUser.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("ROLE_SUPER_ADMIN")));
    }

    @Test
    void constructor_ShouldLoadUsersFromMetaStore() {
        // Arrange
        InMemoryUserService.UsersSnapshot snapshot = new InMemoryUserService.UsersSnapshot(
                java.util.List.of(
                        new InMemoryUserService.UserDto("loadeduser", "encoded_password", true, 
                                java.util.List.of("ROLE_USER"))
                )
        );
        when(metaStoreService.getJson("users", InMemoryUserService.UsersSnapshot.class))
                .thenReturn(snapshot);

        // Act
        InMemoryUserService newUserService = new InMemoryUserService(
                passwordEncoder, "admin", "admin123", metaStoreService);

        // Assert
        UserDetails loadedUser = newUserService.loadUserByUsername("loadeduser");
        assertNotNull(loadedUser);
        assertEquals("loadeduser", loadedUser.getUsername());
        assertEquals("encoded_password", loadedUser.getPassword());
        assertTrue(loadedUser.isEnabled());
    }

    @Test
    void constructor_WithNullSnapshot_ShouldNotLoadUsers() {
        // Arrange
        when(metaStoreService.getJson("users", InMemoryUserService.UsersSnapshot.class))
                .thenReturn(null);

        // Act
        InMemoryUserService newUserService = new InMemoryUserService(
                passwordEncoder, "admin", "admin123", metaStoreService);

        // Assert
        assertThrows(UsernameNotFoundException.class, () -> {
            newUserService.loadUserByUsername("loadeduser");
        });
    }

    @Test
    void userRecord_ShouldBeCreatedCorrectly() {
        // Act
        InMemoryUserService.UserRecord record = new InMemoryUserService.UserRecord(
                "testuser", "passwordhash", true, Set.of("ROLE_USER"));

        // Assert
        assertEquals("testuser", record.username());
        assertEquals("passwordhash", record.passwordHash());
        assertTrue(record.active());
        assertEquals(Set.of("ROLE_USER"), record.roles());
    }

    @Test
    void userDto_ShouldBeCreatedCorrectly() {
        // Act
        InMemoryUserService.UserDto dto = new InMemoryUserService.UserDto(
                "testuser", "passwordhash", true, java.util.List.of("ROLE_USER"));

        // Assert
        assertEquals("testuser", dto.username());
        assertEquals("passwordhash", dto.passwordHash());
        assertTrue(dto.active());
        assertEquals(java.util.List.of("ROLE_USER"), dto.roles());
    }

    @Test
    void usersSnapshot_ShouldBeCreatedCorrectly() {
        // Arrange
        java.util.List<InMemoryUserService.UserDto> users = java.util.List.of(
                new InMemoryUserService.UserDto("user1", "hash1", true, java.util.List.of("ROLE_USER")),
                new InMemoryUserService.UserDto("user2", "hash2", false, java.util.List.of("ROLE_ADMIN"))
        );

        // Act
        InMemoryUserService.UsersSnapshot snapshot = new InMemoryUserService.UsersSnapshot(users);

        // Assert
        assertEquals(2, snapshot.users().size());
        assertEquals("user1", snapshot.users().get(0).username());
        assertEquals("user2", snapshot.users().get(1).username());
    }
}
