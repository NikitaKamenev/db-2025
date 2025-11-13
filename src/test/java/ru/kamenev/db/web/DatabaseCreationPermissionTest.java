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
import ru.kamenev.db.api.Permissions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class DatabaseCreationPermissionTest {
    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void dynProps(DynamicPropertyRegistry r) throws Exception {
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("db-create-root");
        r.add("app.db.rootDir", tmp::toString);
    }

    private String login(String u, String p) throws Exception {
        String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\""+u+"\",\"password\":\""+p+"\"}"))
                .andReturn().getResponse().getContentAsString();
        if (!resp.contains("accessToken")) return null;
        return resp.replace("{\"accessToken\":\"", "").replace("\"}", "");
    }

    @Test
    void userWithCreateDbPermissionCanCreateAndGetsFullRights() throws Exception {
        String admin = login("admin","admin");
        assertThat(admin).isNotNull();

        mockMvc.perform(post("/admin/users").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"password\":\"p\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/admin/access/global").header("Authorization","Bearer "+admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"bob\",\"permissionsMask\":"+Permissions.CREATE_DB+"}"))
                .andExpect(status().isNoContent());
        String bob = login("bob","p");

        mockMvc.perform(post("/databases").header("Authorization","Bearer "+bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbId\":\"bobdb\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/db/bobdb/kv/x").header("Authorization","Bearer "+bob).contentType(MediaType.APPLICATION_OCTET_STREAM).content("1".getBytes()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/db/bobdb/kv/x").header("Authorization","Bearer "+bob))
                .andExpect(status().isOk());
    }
}


