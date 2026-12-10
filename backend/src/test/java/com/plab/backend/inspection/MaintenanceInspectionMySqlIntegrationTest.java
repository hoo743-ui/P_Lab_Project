package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.inspection.dto.CreateMaintenanceRecordRequest;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
        "plab.inspection.check-enabled=true",
        "plab.maintenance.create-enabled=true",
        "plab.maintenance.read-enabled=true"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_DB_URL", matches = ".+")
class MaintenanceInspectionMySqlIntegrationTest {

    private static final String RECORDS = "/api/maintenance-records";
    private static final String DETAIL = RECORDS + "/{id}";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private InspectionItemCheckService checks;
    @Autowired private MaintenanceRecordCreateService creates;
    @Autowired private PlatformTransactionManager transactions;

    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("MIGRATION_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("MIGRATION_TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("MIGRATION_TEST_DB_PASSWORD"));
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Test
    void checksCreatesListsReadsEditsConfirmsAndDeletesRecord() throws Exception {
        long id = fixture(1);
        mvc.perform(withCsrf(put("/api/inspection-requests/{request}/items/{item}/check", id, id)
                        .contentType("application/json").content("{\"checked\":true}"))
                        .with(user(email(id)).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.checked").value(true))
                .andExpect(jsonPath("$.data.sensor").value("TP2"));

        var created = mvc.perform(withCsrf(post(RECORDS).contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("inspection_item_id", id,
                                "maintenance_date", "2026-10-01", "part_name", "Valve", "action_description", "Checked"))))
                        .with(user(email(id)).roles("USER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sensor").value("TP2"))
                .andReturn();
        long recordId = json.readTree(created.getResponse().getContentAsByteArray())
                .path("data").path("record_id").asLong();

        mvc.perform(get(RECORDS).param("request_id", Long.toString(id)).with(user(email(id)).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].record_id").value(recordId))
                .andExpect(jsonPath("$.data.items[0].sensor").value("TP2"));
        String tag = mvc.perform(get(DETAIL, recordId).with(user(email(id)).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sensor").value("TP2"))
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(tag).isNotBlank();
        String updatedTag = mvc.perform(withCsrf(patch(DETAIL, recordId).header(HttpHeaders.IF_MATCH, tag)
                        .contentType("application/json").content("{\"action_description\":\"Replaced valve\"}"))
                        .with(user(email(id + 1)).roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(updatedTag).isNotBlank().isNotEqualTo(tag);
        mvc.perform(get(DETAIL, recordId).with(user(email(id)).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.action_description").value("Replaced valve"));

        var confirmed = mvc.perform(withCsrf(post(DETAIL + "/confirmation", recordId)
                        .header(HttpHeaders.IF_MATCH, updatedTag)).with(user(email(id + 1)).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.confirmed_by.id").value(id + 1))
                .andReturn();
        int version = json.readTree(confirmed.getResponse().getContentAsByteArray())
                .path("data").path("version").asInt();
        mvc.perform(withCsrf(delete(DETAIL, recordId).header(HttpHeaders.IF_MATCH, "\"" + version + "\""))
                        .with(user(email(id + 1)).roles("ADMIN")))
                .andExpect(status().isNoContent());
        mvc.perform(get(DETAIL, recordId).with(user(email(id)).roles("USER")))
                .andExpect(status().isNotFound());
        mvc.perform(get(RECORDS).param("request_id", Long.toString(id)).with(user(email(id)).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty());
        assertThat(checked(id)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void cancellationAndCreationWaitForSameRequestLock(boolean cancelFirst) throws Exception {
        long id = fixture(cancelFirst ? 2 : 3);
        checks.save(id, id, true, email(id));

        Callable<Object> cancel = () -> checks.save(id, id, false, email(id));
        Callable<Object> create = () -> creates.create(new CreateMaintenanceRecordRequest(
                id, LocalDate.of(2026, 10, 1), "Valve", "Checked"), email(id));
        var transaction = new TransactionTemplate(transactions);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var waiting = transaction.execute(status -> {
                assertThat(jdbc.queryForObject("select @@transaction_isolation", String.class))
                        .isEqualTo("READ-COMMITTED");
                if (cancelFirst) {
                    checks.save(id, id, false, email(id));
                } else {
                    creates.create(new CreateMaintenanceRecordRequest(
                            id, LocalDate.of(2026, 10, 1), "Valve", "Checked"), email(id));
                }
                var second = executor.submit(cancelFirst ? create : cancel);
                awaitRequestLock(id);
                assertThat(second.isDone()).isFalse();
                return second;
            });
            assertThatThrownBy(() -> waiting.get(10, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(BusinessException.class)
                    .satisfies(error -> assertThat(((BusinessException) error.getCause()).getErrorCode())
                            .isEqualTo(cancelFirst ? MaintenanceRecordErrorCode.CHECK_INCOMPLETE
                                    : InspectionRequestErrorCode.CHECK_LOCKED));
        }
        assertThat(checked(id)).isEqualTo(!cancelFirst);
        assertThat(jdbc.queryForObject("select count(*) from maintenance_records where item_id=?", Long.class, id))
                .isEqualTo(cancelFirst ? 0L : 1L);
    }

    private void awaitRequestLock(long requestId) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        do {
            long waits = jdbc.queryForObject("""
                    select count(*)
                    from performance_schema.data_lock_waits waits
                    join performance_schema.data_locks locks
                      on locks.ENGINE_LOCK_ID = waits.REQUESTING_ENGINE_LOCK_ID
                     and locks.ENGINE = waits.ENGINE
                    where locks.OBJECT_SCHEMA = database()
                      and locks.OBJECT_NAME = 'inspection_requests'
                      and locks.INDEX_NAME = 'PRIMARY'
                      and locks.LOCK_DATA = ?
                    """, Long.class, Long.toString(requestId));
            if (waits > 0) {
                return;
            }
            try {
                Thread.sleep(25);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError(exception);
            }
        } while (System.nanoTime() < deadline);
        throw new AssertionError("No MySQL row-lock wait for inspection request " + requestId);
    }

    private boolean checked(long id) {
        return jdbc.queryForObject("select checked from inspection_items where item_id=?", Boolean.class, id);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        var cookie = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }

    private long fixture(int sequence) {
        long id = 95_000 + 100L * sequence;
        insertUser(id, "USER");
        insertUser(id + 1, "ADMIN");
        jdbc.update("insert into equipments(equipment_id,equipment_code,equipment_name) values(?,?,?)",
                id, "MAINTENANCE-" + id, "Maintenance fixture");
        jdbc.update("insert into analysis_sessions(session_id,user_id,data_date,status) values(?,?,?,'SUBMITTED')",
                id, id, LocalDate.of(2026, 10, sequence));
        jdbc.update("""
                insert into uploaded_files
                    (file_id,session_id,equipment_id,original_name,file_path,file_size,uploaded_by,validation_status)
                values(?,?,?,'fixture','fixture',1,?,'VALID')
                """, id, id, id, id);
        jdbc.update("""
                insert into analysis_results(result_id,session_id,equipment_id,file_id,status,health_index,risk_level)
                values(?,?,?,?,'COMPLETED',90,'NORMAL')
                """, id, id, id, id);
        jdbc.update("insert into sensor_results(sensor_result_id,result_id,sensor_name,ai_status) values(?,?,'TP2','normal')",
                id, id);
        jdbc.update("""
                insert into judgments(judgment_id,sensor_result_id,judged_by,judgment,judged_at)
                values(?,?,?,'NORMAL',UTC_TIMESTAMP())
                """, id, id, id);
        jdbc.update("""
                insert into inspection_requests(request_id,session_id,admin_id,requested_at,closes_at)
                values(?,?,?,UTC_TIMESTAMP(),UTC_TIMESTAMP()+INTERVAL 1 HOUR)
                """, id, id, id + 1);
        jdbc.update("""
                insert into inspection_request_equipments(request_equipment_id,request_id,session_id,equipment_id)
                values(?,?,?,?)
                """, id, id, id, id);
        jdbc.update("insert into inspection_items(item_id,request_id,request_equipment_id,judgment_id) values(?,?,?,?)",
                id, id, id, id);
        return id;
    }

    private void insertUser(long id, String role) {
        jdbc.update("insert into users(user_id,email,password,name,role) values(?,?,?,?,?)",
                id, email(id), UUID.randomUUID().toString(), role, role);
    }

    private static String email(long id) {
        return "maintenance-integration-" + id + "@example.test";
    }
}
