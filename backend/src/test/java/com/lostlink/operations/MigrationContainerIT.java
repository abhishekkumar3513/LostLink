package com.lostlink.operations;

import java.sql.DriverManager;
import java.time.Duration;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import static org.junit.jupiter.api.Assertions.*;

class MigrationContainerIT {
    @Test void migrateFreshPostgisAndVectorDatabaseTwice() throws Exception {
        String password=java.util.UUID.randomUUID().toString();
        try (var pg=new GenericContainer<>("lostlink-postgres:16").withExposedPorts(5432)
                .withEnv("POSTGRES_PASSWORD",password)
                .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofSeconds(90)))) {
            pg.start();
            String url="jdbc:postgresql://"+pg.getHost()+":"+pg.getMappedPort(5432)+"/postgres";
            try (var con=DriverManager.getConnection(url,"postgres",password);
                 var sql=con.createStatement()) {
                sql.execute("create role lostlink_app");
                var flyway=Flyway.configure().dataSource(url,"postgres",password).load();
                assertTrue(flyway.migrate().migrationsExecuted>=9);
                assertEquals(0,flyway.migrate().migrationsExecuted);
                flyway.validate();
                try (var r=sql.executeQuery("select ST_DWithin('POINT(0 0)'::geography,'POINT(0 0)'::geography,1), '[1,2]'::vector <-> '[1,2]'::vector")) {
                    assertTrue(r.next());
                    assertTrue(r.getBoolean(1));
                    assertEquals(0,r.getDouble(2));
                }
            }
        }
    }
}
