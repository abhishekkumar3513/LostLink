package com.lostlink.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StatusControllerTest {
    @Test
    void distinguishesMissingExtensionsFromUnreachableInference() throws Exception {
        var db = mock(JdbcClient.class, RETURNS_DEEP_STUBS);
        when(db.sql(anyString()).query(Boolean.class).single()).thenReturn(false, true);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://ml/health")).andRespond(withSuccess(
                "{\"status\":\"UP\",\"models_loaded\":0}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://ml/health")).andRespond(withServerError());
        var mvc = MockMvcBuilders.standaloneSetup(
                new StatusController(new Connectivity(db, builder, "http://ml"))).build();

        mvc.perform(get("/api/v1/status")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.database").value(false))
                .andExpect(jsonPath("$.modelsLoaded").value(0));
        mvc.perform(get("/api/v1/status")).andExpect(jsonPath("$.database").value(true))
                .andExpect(jsonPath("$.ml").value(false))
                .andExpect(jsonPath("$.modelsLoaded").isEmpty());
        server.verify();
    }
}
