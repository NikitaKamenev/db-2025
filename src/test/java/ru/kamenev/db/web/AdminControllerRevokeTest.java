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
public class AdminControllerRevokeTest {
    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void dynProps(DynamicPropertyRegistry r) throws Exception {
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("revoke-root");
        r.add("app.db.rootDir", tmp::toString);
    }

    private String login(String u, String p) throws Exception {
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\""+u+"\",\"password\":\""+p+"\"}"))
                .andReturn().getResponse().getContentAsString();
        if (!resp.contains("accessToken")) return null;
        return resp.replace("{\"accessToken\":\"", "").replace("\"}", "");
    }

    @Test
    void revokeRemovesAccess() throws Exception {
        String admin = login("admin","admin");
        assertThat(admin).isNotNull();
        mockMvc.perform(post("/admin/databases").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbId\":\"revoke-db\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/admin/users").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"kate\",\"password\":\"p\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/admin/databases/revoke-db/access").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"kate\",\"permissionsMask\":3}"))
                .andExpect(status().isNoContent());
        String kate = login("kate","p");
        assertThat(kate).isNotNull();
        // allowed to PUT
        mockMvc.perform(put("/db/revoke-db/kv/a").header("Authorization","Bearer "+kate)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM).content("1".getBytes()))
                .andExpect(status().isNoContent());
        // revoke
        mockMvc.perform(delete("/admin/databases/revoke-db/access/kate").header("Authorization","Bearer "+admin))
                .andExpect(status().isNoContent());
        // now forbidden
        mockMvc.perform(get("/db/revoke-db/kv/a").header("Authorization","Bearer "+kate))
                .andExpect(status().isForbidden());
    }
}


