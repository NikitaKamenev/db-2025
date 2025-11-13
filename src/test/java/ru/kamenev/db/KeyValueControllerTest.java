package ru.kamenev.db;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class KeyValueControllerTest {
	@Autowired
	MockMvc mockMvc;

	@DynamicPropertySource
	static void dynProps(DynamicPropertyRegistry r) throws Exception {
		java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("kv-test-root");
		r.add("app.db.rootDir", tmp::toString);
	}

	private String login(String u, String p) throws Exception {
		String resp = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\""+u+"\",\"password\":\""+p+"\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return resp.replace("{\"accessToken\":\"", "").replace("\"}", "");
	}

	@Test
	void fullFlow() throws Exception {
		String admin = login("admin","admin");

		mockMvc.perform(post("/admin/databases").header("Authorization","Bearer "+admin)
				.contentType(MediaType.APPLICATION_JSON).content("{\"dbId\":\"t\"}"))
				.andExpect(status().isCreated());

		mockMvc.perform(put("/db/t/kv/foo").header("Authorization","Bearer "+admin)
				.contentType(MediaType.APPLICATION_OCTET_STREAM).content("bar".getBytes()))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/db/t/kv/foo").header("Authorization","Bearer "+admin))
				.andExpect(status().isOk())
				.andExpect(content().bytes("bar".getBytes()));
		mockMvc.perform(delete("/db/t/kv/foo").header("Authorization","Bearer "+admin))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/db/t/kv/foo").header("Authorization","Bearer "+admin))
				.andExpect(status().isNotFound());
	}
} 