package com.lostlink.auth;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static com.lostlink.auth.TokenStore.Purpose.RESET;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IdentityIT {
    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @Autowired BCryptPasswordEncoder passwords;
    @Autowired IdentityService identity;
    @Autowired TokenStore tokens;

    private UUID fixture(String role, String password) {
        UUID id = UUID.randomUUID();
        db.sql("insert into users(id,email,display_name,password_hash,verified) values (?,?,?,?,true)")
                .params(id, id + "@example.test", "Test fixture", passwords.encode(password)).update();
        db.sql("insert into user_roles(user_id,role) values (?,?)").params(id, role).update();
        return id;
    }

    @Test
    void correlationAndMonitoringBoundary() throws Exception {
        var result=mvc.perform(get("/api/v1/status").header("X-Request-Id","caller-value"))
                .andExpect(status().isOk()).andReturn();
        UUID.fromString(result.getResponse().getHeader("X-Request-Id"));
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        String password=UUID.randomUUID().toString();
        String token=identity.login(fixture("USER",password)+"@example.test",password).access();
        mvc.perform(get("/actuator/prometheus").header("Authorization","Bearer "+token))
                .andExpect(status().isForbidden());
        mvc.perform(get("/actuator/env").header("Authorization","Bearer "+token))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvalRequiresIndependentPlatformAdmin() throws Exception {
        String password=UUID.randomUUID().toString();
        UUID user=fixture("USER",password),admin=fixture("PLATFORM_ADMIN",password);
        String bearer="Bearer "+identity.login(user+"@example.test",password).access();
        String moderator="Bearer "+identity.login(admin+"@example.test",password).access();
        String path="/api/v1/organizations";
        var response=mvc.perform(post(path).header("Authorization",bearer).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test "+user+"\"}")).andExpect(status().isOk()).andReturn();
        String id=response.getResponse().getContentAsString().replace("\"","");
        mvc.perform(get(path+"/"+id).header("Authorization",bearer)).andExpect(status().isNotFound());
        String approval="/api/v1/admin/organizations/"+id;
        for (String token:new String[]{bearer,moderator}) {
            mvc.perform(patch(approval).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"decision\":\"APPROVE\"}")).andExpect(status().is(token.equals(bearer)?403:204));
        }
        mvc.perform(get(path+"/"+id).header("Authorization",bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.found").value(0));
        mvc.perform(get("/api/v1/admin/overview").header("Authorization",moderator)).andExpect(status().isOk());
        for (String queue:new String[]{"USERS","REPORTS","DISPUTES","FLAGS","FAILURES","ORGANIZATIONS"}) {
            mvc.perform(get("/api/v1/admin/queues/"+queue).header("Authorization",moderator)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/admin/queues/AUDIT").header("Authorization",moderator))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].event").value("APPROVE"));
    }

    @Test
    void onlyPlatformAdminCanSuspendAndReactivationCannotRestoreOldSessions() throws Exception {
        String password = UUID.randomUUID().toString();
        UUID member = fixture("USER", password);
        UUID org = fixture("ORGANIZATION_ADMIN", password);
        UUID admin = fixture("PLATFORM_ADMIN", password);
        String userToken = identity.login(member + "@example.test", password).access();
        String orgToken = identity.login(org + "@example.test", password).access();
        String adminToken = identity.login(admin + "@example.test", password).access();
        String path = "/api/v1/admin/users/" + member + "/suspension";
        mvc.perform(patch(path).header("Authorization", "Bearer " + orgToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"suspended\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(path).header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"suspended\":true}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch(path).header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"suspended\":false}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isUnauthorized());
        String renewed = identity.login(member + "@example.test", password).access();
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + renewed))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(member.toString()));
    }

    @Test
    void storesOnlyDigestAndRejectsExpiredOrWrongPurpose() {
        UUID id = fixture("USER", UUID.randomUUID().toString());
        String raw = tokens.issue(id, RESET, UUID.randomUUID(), Instant.now().plusSeconds(300));
        String stored = db.sql("select digest from session_tokens where user_id=?").param(id).query(String.class).single();
        assertNotEquals(raw, stored);
        assertTrue(tokens.lookup(raw, RESET).isPresent());
        assertTrue(tokens.lookup(raw, TokenStore.Purpose.VERIFY).isEmpty());
        db.sql("""
                update session_tokens set created_at=now()-interval '1 hour', expires_at=now()-interval '1 minute'
                where user_id=?
                """).param(id).update();
        assertTrue(tokens.lookup(raw, RESET).isEmpty());
        assertFalse(tokens.consume(raw));
    }
}
