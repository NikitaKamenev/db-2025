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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class MaintenanceEndpointsTest {
    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void dynProps(DynamicPropertyRegistry r) throws Exception {
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("maint-root");
        r.add("app.db.rootDir", tmp::toString);
    }

    private String login(String u, String p) throws Exception {
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\""+u+"\",\"password\":\""+p+"\"}"))
                .andReturn().getResponse().getContentAsString();
        if (!resp.contains("accessToken")) return null;
        return resp.replace("{\"accessToken\":\"", "").replace("\"}", "");
    }

    @Test
    void flushAndCompactRequireAdminPermission() throws Exception {
        String admin = login("admin","admin");
        assertThat(admin).isNotNull();
        mockMvc.perform(post("/admin/databases").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbId\":\"mdb\"}"))
                .andExpect(status().isCreated());
        // create and grant only READ
        mockMvc.perform(post("/admin/users").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"tom\",\"password\":\"p\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/admin/databases/mdb/access").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"tom\",\"permissionsMask\":1}"))
                .andExpect(status().isNoContent());
        String tom = login("tom","p");
        // tom cannot flush/compact
        mockMvc.perform(post("/db/mdb/kv/flush").header("Authorization","Bearer "+tom))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/db/mdb/kv/compact").header("Authorization","Bearer "+tom))
                .andExpect(status().isForbidden());
        // grant ADMIN (8)
        mockMvc.perform(post("/admin/databases/mdb/access").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"tom\",\"permissionsMask\":9}"))
                .andExpect(status().isNoContent());
        // now allowed
        mockMvc.perform(post("/db/mdb/kv/flush").header("Authorization","Bearer "+tom))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/db/mdb/kv/compact").header("Authorization","Bearer "+tom))
                .andExpect(status().isNoContent());
    }
}


