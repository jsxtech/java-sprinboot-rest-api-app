package com.example;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {
    private final UserService service = mock(UserService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new UserController(service))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void invalidInputsRemainBadRequests() throws Exception {
        mvc.perform(get("/api/users/email"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        mvc.perform(get("/api/users/invalid")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unsupportedMethodPreservesAllowHeader() throws Exception {
        mvc.perform(patch("/api/users/1")).andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")));
    }

    @Test
    void concurrentChangeReturnsConflict() throws Exception {
        when(service.getById(1L)).thenThrow(new OptimisticLockingFailureException("stale"));
        mvc.perform(get("/api/users/1")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void unexpectedFailureKeepsPersonalDataOutOfResponseAndLogs(CapturedOutput output) throws Exception {
        String email = "private@example.com";
        when(service.getById(1L)).thenThrow(new IllegalStateException(email));
        var result = mvc.perform(get("/api/users/1")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected error occurred")).andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain(email);
        assertThat(output.getAll()).contains("IllegalStateException").doesNotContain(email);
    }
}
