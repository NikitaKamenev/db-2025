package ru.kamenev.db;

import org.junit.jupiter.api.BeforeEach;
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
public class IntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    private String adminToken;

    @DynamicPropertySource
    static void dynProps(DynamicPropertyRegistry r) throws Exception {
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("it-root");
        r.add("app.db.rootDir", tmp::toString);
    }

    @BeforeEach
    void loginAdmin() throws Exception {
        String body = "{\"username\":\"admin\",\"password\":\"admin\"}";
        String resp = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(resp).contains("accessToken");
        adminToken = resp.replace("{\"accessToken\":\"", "").replace("\"}", "");
    }

    @Test
    void fullFlow_withPermissions_persistsOnDisk() throws Exception {
        // create database
        mockMvc.perform(post("/admin/databases")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dbId\":\"itdb\"}"))
                .andExpect(status().isCreated());

        // create user
        mockMvc.perform(post("/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ivan\",\"password\":\"pass\"}"))
                .andExpect(status().isCreated());

        // grant RWD
        mockMvc.perform(post("/admin/databases/itdb/access")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ivan\",\"permissionsMask\":7}"))
                .andExpect(status().isNoContent());

        // login user
        String respUser = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ivan\",\"password\":\"pass\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String userToken = respUser.replace("{\"accessToken\":\"", "").replace("\"}", "");

        // put
        mockMvc.perform(put("/db/itdb/kv/hello")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content("world".getBytes()))
                .andExpect(status().isNoContent());

        // get
        mockMvc.perform(get("/db/itdb/kv/hello")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(content().bytes("world".getBytes()));

        // delete
        mockMvc.perform(delete("/db/itdb/kv/hello")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNoContent());
    }
}


