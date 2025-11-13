package ru.kamenev.db.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class KeyValueControllerPermissionTest {
    @Autowired
    private MockMvc mockMvc;

    private static Path root;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws IOException {
        root = Files.createTempDirectory("dbroot");
        r.add("app.db.rootDir", () -> root.toString());
    }

    private String login(String u, String p) throws Exception {
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\""+u+"\",\"password\":\""+p+"\"}"))
                .andReturn().getResponse().getContentAsString();
        if (!resp.contains("accessToken")) return null;
        return resp.replace("{\"accessToken\":\"", "").replace("\"}", "");
    }

    @Test
    void permissionDeniedThenGranted() throws Exception {
        // admin login
        String admin = login("admin","admin");
        assertThat(admin).isNotNull();
        // create db
        mockMvc.perform(post("/admin/databases").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"dbId\":\"pdb\"}"))
                .andExpect(status().isCreated());
        // create user
        mockMvc.perform(post("/admin/users").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"bob\",\"password\":\"p\"}"))
                .andExpect(status().isCreated());

        String bob = login("bob","p");
        assertThat(bob).isNotNull();

        // try GET without access → 403
        mockMvc.perform(get("/db/pdb/kv/k").header("Authorization","Bearer "+bob))
                .andExpect(status().isForbidden());

        // grant READ
        mockMvc.perform(post("/admin/databases/pdb/access").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"bob\",\"permissionsMask\":1}"))
                .andExpect(status().isNoContent());

        // still 404 because no value, but auth ok
        mockMvc.perform(get("/db/pdb/kv/k").header("Authorization","Bearer "+bob))
                .andExpect(status().isNotFound());
    }
}


