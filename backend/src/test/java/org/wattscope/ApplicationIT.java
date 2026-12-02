package org.wattscope;

import com.fasterxml.jackson.databind.*;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.*;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ApplicationIT {
    static PostgreSQLContainer<?> postgres;
    static final String SCHEMA="wattscope_it_"+UUID.randomUUID().toString().replace("-","");
    static final String ROOT="/api/v1/meters";
    static final String HOST="127.0.0.1:8080", WRITE="X-WattScope-Request";
    static final String RANGE="?from=2025-06-01T16:00:00Z&to=2025-06-02T16:00:00Z";

    @TestConfiguration static class FixedClock {
        @Bean @Primary Clock fixed() { return Clock.fixed(Instant.parse("2026-01-01T04:00:00Z"),ZoneOffset.UTC); }
    }
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        String url=System.getenv("WATTSCOPE_TEST_JDBC_URL");
        if (url==null || url.isBlank()) {
            postgres=new PostgreSQLContainer<>("postgres:17-alpine");
            postgres.start();
            registry.add("spring.datasource.url",postgres::getJdbcUrl);
            registry.add("spring.datasource.username",postgres::getUsername);
            registry.add("spring.datasource.password",postgres::getPassword);
        } else {
            registry.add("spring.datasource.url",()->url + (url.contains("?")?"&":"?") + "currentSchema=" + SCHEMA);
            registry.add("spring.datasource.username",()->System.getenv("WATTSCOPE_TEST_DB_USER"));
            registry.add("spring.datasource.password",()->System.getenv("WATTSCOPE_TEST_DB_PASSWORD"));
        }
        registry.add("spring.flyway.schemas",()->SCHEMA);
        registry.add("spring.flyway.default-schema",()->SCHEMA);
        registry.add("spring.datasource.hikari.connection-init-sql",()->"SET search_path TO "+SCHEMA);
    }
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired DataSource dataSource;
    @Autowired Flyway flyway;
    @AfterAll void release() {
        // Every run owns a random schema. Never clean the database or another run's schema.
        jdbc.execute("DROP SCHEMA "+SCHEMA+" CASCADE");
        if (postgres!=null) postgres.stop();
    }
    JsonNode call(MockHttpServletRequestBuilder request,int expected) throws Exception {
        var response=mvc.perform(request.header("Host",HOST)).andExpect(status().is(expected)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }
    JsonNode postJson(String path,String body,int expected) throws Exception {
        return call(post(path).contentType("application/json").header(WRITE,"1").content(body),expected);
    }
    JsonNode patchJson(String path,String body,int expected) throws Exception {
        return call(patch(path).contentType("application/json").header(WRITE,"1").content(body),expected);
    }
    String newMeter(String id) throws Exception {
        var result=postJson(ROOT,"{\"id\":\""+id+"\",\"name\":\"Lab\"}",201);
        assertThat(result.get("id").asText()).isEqualTo(id);
        return ROOT+"/"+id;
    }
    JsonNode upload(String path,String csv,int expected) throws Exception {
        var file=new MockMultipartFile("file","input.csv","text/csv",csv.getBytes(StandardCharsets.UTF_8));
        return call(multipart(path+"/imports/csv").file(file).header(WRITE,"1"),expected);
    }
    @Test void migrationIsRepeatableAndDemoAgreesWithGoldenTotals() throws Exception {
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        var result=call(get(ROOT+"/demo-home/summary?from=2025-05-31T16:00:00Z&to=2025-06-08T16:00:00Z"),200);
        assertThat(result.get("observedSlots").asInt()).isEqualTo(672);
        assertThat(result.get("expectedSlots").asInt()).isEqualTo(768);
        assertThat(result.get("energyKwh").asText()).isEqualTo("108.20400");
        var day=call(get(ROOT+"/demo-home/summary?from=2025-06-07T16:00:00Z&to=2025-06-08T16:00:00Z"),200);
        assertThat(day.at("/latest/avgPowerW").asInt()).isEqualTo(238);
        assertThat(day.get("energyKwh").asText()).isEqualTo("15.52200");
        assertThat(call(get("/health/ready"),200).path("status").asText()).isEqualTo("UP");
    }
    @Test void assetLifecyclePaginationAndReadOnlyHistory() throws Exception {
        String meter=newMeter("asset-it");
        patchJson(meter,"{\"name\":\"New name\",\"location\":\"Roof\"}",200);
        assertThat(patchJson(meter,"{\"location\":null}",200).get("location").isNull()).isTrue();
        postJson(meter+"/devices","{\"id\":\"fan\",\"name\":\"Fan\"}",201);
        patchJson(meter+"/devices/fan","{\"archived\":true}",200);
        assertThat(call(get(meter+"/devices"),200).get("total").asInt()).isZero();
        assertThat(call(get(meter+"/devices?includeArchived=true"),200).get("total").asInt()).isOne();
        patchJson(meter+"/devices/fan","{\"name\":\"Ceiling fan\",\"archived\":false}",200);
        upload(meter,DomainTest.CSV,200);
        patchJson(meter,"{\"archived\":true}",200);
        upload(meter,DomainTest.CSV,409);
        patchJson(meter+"/devices/fan","{\"name\":\"Blocked\"}",409);
        assertThat(call(get(meter+"/summary"+RANGE),200).get("observedSlots").asInt()).isEqualTo(4);
        patchJson(meter,"{\"archived\":false}",200);
        assertThat(upload(meter,DomainTest.CSV,200).get("skipped").asInt()).isEqualTo(4);
        call(get(ROOT+"?size=101"),422);
        call(get(ROOT+"?includeArchived=perhaps"),422);
        call(get(ROOT+"?bad=true"),422);
        postJson(ROOT,"{\"id\":\"asset-it\",\"name\":\"duplicate\"}",409);
    }
    @Test void sampleImportFeesExportAndAtomicConflict() throws Exception {
        String m=newMeter("sample-it");
        assertThat(upload(m,DomainTest.CSV,200).get("inserted").asInt()).isEqualTo(4);
        assertThat(upload(m,DomainTest.CSV,200).get("skipped").asInt()).isEqualTo(4);
        var summary=call(get(m+"/summary"+RANGE),200);
        assertThat(summary.at("/sourceCounts/CSV").asInt()).isEqualTo(4);
        assertThat(summary.get("energyKwh").asText()).isEqualTo("1.10000");
        assertThat(summary.at("/latest/start").asText()).isEqualTo("2025-06-02T10:00:00Z");
        assertThat(call(get(m+"/cost"+RANGE+"&tariffId=example-tou"),200).get("estimatedCost").asText()).isEqualTo("0.90");
        assertThat(call(get(m+"/cost"+RANGE+"&tariffId=example-flat"),200).get("estimatedCost").asText()).isEqualTo("0.66");
        String csv=mvc.perform(get(m+"/export.csv"+RANGE).header("Host",HOST)).andExpect(status().isOk())
                .andExpect(header().exists("Content-Disposition")).andReturn().getResponse().getContentAsString();
        assertThat(csv.lines()).hasSize(5);
        assertThat(csv).startsWith("interval_start,avg_power_w\n2025-06-01T23:45:00Z,800\n").doesNotContain("\r");
        String copy=newMeter("copy-it");
        upload(copy,csv,200);
        assertThat(call(get(copy+"/summary"+RANGE),200)).isEqualTo(summary);
        var conflict=upload(m,"interval_start,avg_power_w\n2025-06-01T16:00:00Z,1\n2025-06-01T23:45:00Z,1",409);
        assertThat(conflict.get("record").asInt()).isEqualTo(3);
        var invalid=upload(m,"interval_start,avg_power_w\n2025-06-02T00:00:00Z,1\nbad,5",422);
        assertThat(invalid.at("/errors/0/record").asInt()).isEqualTo(3);
        assertThat(call(get(m+"/summary"+RANGE),200)).isEqualTo(summary);
        for(String unit:List.of("HOUR","DAY","MONTH")) {
            var buckets=call(get(m+"/series"+RANGE+"&bucket="+unit),200).get("items");
            var sum=java.math.BigDecimal.ZERO;
            for (var bucket:buckets) {
                if (!bucket.get("energyKwh").isNull()) sum=sum.add(new java.math.BigDecimal(bucket.get("energyKwh").asText()));
            }
            assertThat(sum).isEqualByComparingTo("1.10000");
        }
    }
    @Test void simulatorSourceConflictAndElapsedWindows() throws Exception {
        String m=newMeter("sim-it");
        String spec="{\"from\":\"2025-12-31T16:00:00Z\",\"to\":\"2026-01-01T03:45:00Z\",\"seed\":0}";
        assertThat(postJson(m+"/simulations",spec,200).at("/inserted").asInt()).isEqualTo(47);
        assertThat(postJson(m+"/simulations",spec,200).at("/skipped").asInt()).isEqualTo(47);
        var result=call(get(m+"/summary?from=2025-12-31T16:00:00Z&to=2026-01-01T16:00:00Z"),200);
        assertThat(result.get("elapsedSlots").asInt()).isEqualTo(48);
        assertThat(result.get("expectedSlots").asInt()).isEqualTo(96);
        assertThat(result.get("observedSlots").asInt()).isEqualTo(47);
        upload(m,"interval_start,avg_power_w\n2025-12-31T16:00:00Z,0",409);
        postJson(m+"/simulations",spec.replace("03:45:00","04:15:00"),422);
        call(get(m+"/series?from=2024-01-01T00:00:00Z&to=2025-01-01T00:00:00Z&bucket=DAY"),200);
        call(get(m+"/series?from=2024-01-01T00:00:00Z&to=2025-01-02T00:00:00Z&bucket=DAY"),422);
    }
    @Test void immutableTariffCreationRepricesWithoutMutatingReadings() throws Exception {
        var m=newMeter("rates-it");
        upload(m,"interval_start,avg_power_w\n2025-06-01T16:00:00Z,400\n2025-06-01T16:15:00Z,400\n",200);
        String body="""
            {"id":"trial-flat","name":"Trial flat rate","kind":"FLAT",
             "periods":[{"startMin":0,"endMin":1440,"label":"All day","rate":"0.0550"}]}
            """;
        var tariff=postJson("/api/v1/tariffs",body,201);
        assertThat(tariff.at("/periods/0/rate").asText()).isEqualTo("0.0550");
        assertThat(call(get("/api/v1/tariffs/trial-flat"),200)).isEqualTo(tariff);
        assertThat(call(get(m+"/cost"+RANGE+"&tariffId=trial-flat"),200).get("estimatedCost").asText()).isEqualTo("0.01");
        postJson("/api/v1/tariffs",body,409);
        postJson("/api/v1/tariffs",body.replace("trial-flat","bad-flat").replace("1440","1425"),422);
        call(get("/api/v1/tariffs/bad-flat"),404);
        assertThat(call(get(m+"/summary"+RANGE),200).get("observedSlots").asInt()).isEqualTo(2);
    }
    @Test void databaseRejectsInvalidWindowsAndIndexesMeterRange() {
        String sql="INSERT INTO interval_reading VALUES(?,?,?,?)";
        var stamp=java.sql.Timestamp.from(Instant.parse("2025-06-01T16:00:00Z"));
        assertThatThrownBy(()->jdbc.update(sql,"no-such-meter",stamp,0,"CSV"))
            .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(()->jdbc.update(sql,"demo-home",stamp,280,"SIMULATED"))
            .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
        assertThatThrownBy(()->jdbc.update(sql,"demo-home",java.sql.Timestamp.from(stamp.toInstant().plusSeconds(1)),0,"CSV"))
            .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        var indexes=jdbc.queryForList("SELECT indexdef FROM pg_indexes WHERE schemaname=? AND tablename='interval_reading'",String.class,SCHEMA);
        assertThat(indexes).anyMatch(def->def.contains("(meter_id, start_at)"));
    }
    @Test void accessErrorsAndProblemMediaAreStable() throws Exception {
        mvc.perform(get(ROOT).header("Host","external.example")).andExpect(status().isForbidden());
        mvc.perform(post(ROOT).header("Host",HOST).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden()).andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        for(String origin:List.of("null","https://external.example","http://127.0.0.1:8080.evil")) {
            call(post(ROOT).header("Origin",origin).header(WRITE,"1").contentType("application/json").content("{}"),403);
        }
        call(post(ROOT).header(WRITE,"1").contentType("text/plain").content("{}"),415);
        call(post(ROOT).header(WRITE,"1").contentType("application/json").content("{"),400);
        postJson(ROOT,"{\"id\":\"blank-name\",\"name\":\"\u00a0\"}",422);
        postJson(ROOT,"{\"id\":\"bad\",\"name\":\"x\",\"unknown\":true}",422);
        call(get("/api/v1/nonexistent"),404);
        call(get(ROOT+"/nonexistent"),404);
        call(get("/assets/nonexistent.js"),404);
    }
    @Test void sizeLimitsAreAtomic() throws Exception {
        String meter=newMeter("limits-it");
        var csv=new StringBuilder("interval_start,avg_power_w\n");
        Instant start=Instant.parse("2024-01-01T00:00:00Z");
        for(int i=0;i<10000;i++) csv.append(start.plusSeconds(i*900L)).append(",1\n");
        assertThat(upload(meter,csv.toString(),200).get("inserted").asInt()).isEqualTo(10000);
        csv.append(start.plusSeconds(10000L*900)).append(",1\n");
        upload(meter,csv.toString(),413);
        upload(meter," ".repeat(2097153),413);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM interval_reading WHERE meter_id='limits-it'",Integer.class)).isEqualTo(10000);
    }
    @Test void concurrentRetriesShareOneCopyAndArchivingSerializes() throws Exception {
        String m=newMeter("concurrent-it");
        try(var executor=Executors.newVirtualThreadPerTaskExecutor()) {
            var gate=new CountDownLatch(1);
            Callable<Integer> upload=()->{gate.await();return upload(m,DomainTest.CSV,200).get("inserted").asInt();};
            var a=executor.submit(upload);
            var b=executor.submit(upload);
            gate.countDown();
            assertThat(List.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS))).containsExactlyInAnyOrder(0,4);
            try(Connection tx=dataSource.getConnection()) {
                tx.setAutoCommit(false);
                try(var ps=tx.prepareStatement("UPDATE meter SET archived=true WHERE id='concurrent-it'")) {ps.executeUpdate();}
                var requested=new CountDownLatch(1);
                var blocked=executor.submit(()->{requested.countDown();return upload(m,DomainTest.CSV,409);});
                requested.await(2,TimeUnit.SECONDS);
                tx.commit();
                assertThat(blocked.get(15,TimeUnit.SECONDS).get("code").asText()).isEqualTo("METER_ARCHIVED");
            }
        }
    }
}
