package com.plab.backend.user;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.plab.backend.user.dto.SignupRequest;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class UserControllerTest {

    private static final String SIGNUP_PATH = "/api/auth/signup";
    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void anonymousSignupReturnsOnlyPublicUserFields() throws Exception {
        SignupRequest request = signupRequest("signup-success@example.com");

        signup(request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.*", hasSize(5)))
                .andExpect(jsonPath("$.data.user.id").isNumber())
                .andExpect(jsonPath("$.data.user.email").value(request.email()))
                .andExpect(jsonPath("$.data.user.name").value("김현장"))
                .andExpect(jsonPath("$.data.user.role").value("USER"))
                .andExpect(jsonPath("$.data.user.created_at").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.user.password").doesNotExist())
                .andExpect(jsonPath("$.data.user.password_hash").doesNotExist());
    }

    @Test
    void duplicateEmailReturnsConflict() throws Exception {
        SignupRequest request = signupRequest("signup-duplicate@example.com");

        signup(request).andExpect(status().isCreated());
        signup(request)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("user_email_duplicated"));
    }

    @Test
    void invalidEmailReturnsBadRequest() throws Exception {
        signup(signupRequest("invalid-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_input"));
    }

    @Test
    void signupWithoutCsrfHeaderReturnsForbidden() throws Exception {
        mockMvc.perform(signupPost(signupRequest("signup-no-csrf@example.com")).cookie(csrfCookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
    }

    @Test
    @WithMockUser
    void authenticatedSignupReturnsConflict() throws Exception {
        signup(signupRequest("signup-authenticated@example.com"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("user_already_authenticated"));
    }

    private ResultActions signup(SignupRequest request) throws Exception {
        Cookie csrf = csrfCookie();
        return mockMvc.perform(signupPost(request).cookie(csrf).header(CSRF_HEADER, csrf.getValue()));
    }

    private Cookie csrfCookie() throws Exception {
        return mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists(CSRF_COOKIE))
                .andReturn()
                .getResponse()
                .getCookie(CSRF_COOKIE);
    }

    private MockHttpServletRequestBuilder signupPost(SignupRequest request) throws Exception {
        return post(SIGNUP_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(request));
    }

    private SignupRequest signupRequest(String email) {
        return new SignupRequest(email, UUID.randomUUID().toString(), "김현장");
    }
}
