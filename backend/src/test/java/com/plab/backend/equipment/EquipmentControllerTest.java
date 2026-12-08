package com.plab.backend.equipment;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EquipmentControllerTest {

    private static final String PATH = "/api/equipment";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void insertEquipment() {
        insert("QA-03", "Main motor");
        insert("P-02", "QA pump");
        insert("P-01", "Air filter");
    }

    @Test
    @WithMockUser(roles = "USER")
    void defaultListReturnsEquipmentInIdOrder() throws Exception {
        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(3)))
                .andExpect(jsonPath("$.data.content[0].equipment_id").isNumber())
                .andExpect(jsonPath("$.data.content[0].equipment_code").value("QA-03"))
                .andExpect(jsonPath("$.data.content[0].equipment_name").value("Main motor"))
                .andExpect(jsonPath("$.data.content[2].equipment_code").value("P-01"))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.total_elements").value(3))
                .andExpect(jsonPath("$.data.total_pages").value(1))
                .andExpect(jsonPath("$.data.has_next").value(false));
    }

    @ParameterizedTest
    @CsvSource({"qa-03, QA-03", "pump, P-02"})
    @WithMockUser(roles = "ADMIN")
    void keywordSearchesCodeAndName(String keyword, String expectedCode) throws Exception {
        mockMvc.perform(get(PATH).param("keyword", "  " + keyword + "  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].equipment_code").value(expectedCode))
                .andExpect(jsonPath("$.data.total_elements").value(1));
    }

    @Test
    @WithMockUser
    void unmatchedKeywordReturnsAnEmptyPage() throws Exception {
        mockMvc.perform(get(PATH).param("keyword", "no matching equipment"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.total_elements").value(0))
                .andExpect(jsonPath("$.data.total_pages").value(0))
                .andExpect(jsonPath("$.data.has_next").value(false));
    }

    @Test
    @WithMockUser
    void pagingPreservesSearchTotals() throws Exception {
        mockMvc.perform(get(PATH).param("keyword", "qa").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].equipment_code").value("QA-03"))
                .andExpect(jsonPath("$.data.has_next").value(true));
        mockMvc.perform(get(PATH).param("keyword", "qa").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].equipment_code").value("P-02"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(1))
                .andExpect(jsonPath("$.data.total_elements").value(2))
                .andExpect(jsonPath("$.data.total_pages").value(2))
                .andExpect(jsonPath("$.data.has_next").value(false));
        mockMvc.perform(get(PATH).param("keyword", "qa").param("page", Integer.toString(Integer.MAX_VALUE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.total_elements").value(2));
    }

    @ParameterizedTest
    @CsvSource({"page, -1", "page, abc", "size, 0", "size, 101", "size, abc"})
    @WithMockUser
    void invalidPageParameterReturnsFieldError(String field, String value) throws Exception {
        mockMvc.perform(get(PATH).param(field, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("validation_error"))
                .andExpect(jsonPath("$.error.fields[0].field").value(field));
    }

    @Test
    @WithMockUser
    void keywordLengthIsCheckedAfterTrimming() throws Exception {
        mockMvc.perform(get(PATH).param("keyword", " " + "a".repeat(100) + " "))
                .andExpect(status().isOk());
        mockMvc.perform(get(PATH).param("keyword", "a".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("keyword"));
    }

    @Test
    void sessionIsRequired() throws Exception {
        mockMvc.perform(get(PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
    }

    private void insert(String code, String name) {
        jdbc.update("""
                INSERT INTO equipments (equipment_code, equipment_name, created_at, updated_at)
                VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, code, name);
    }
}
