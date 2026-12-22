package com.yourapp.expenseinvoice.common;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.yourapp.expenseinvoice.common.exception.BusinessRuleException;
import com.yourapp.expenseinvoice.common.exception.ConflictException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@AutoConfigureMockMvc
@Import(GlobalExceptionHandlerTest.ProbeConfig.class)
class GlobalExceptionHandlerTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void notFoundReturnsProblemDetail404() throws Exception {
        mvc.perform(get("/probe/not-found").with(user("tester")))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void conflictReturns409() throws Exception {
        mvc.perform(get("/probe/conflict").with(user("tester")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void businessRuleReturns422() throws Exception {
        mvc.perform(get("/probe/rule").with(user("tester")))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    void validationFailureReturns400WithFieldErrors() throws Exception {
        mvc.perform(post("/probe/validate").with(user("tester"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void unexpectedErrorReturns500WithoutLeakingDetails() throws Exception {
        mvc.perform(get("/probe/boom").with(user("tester")))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
            .andExpect(jsonPath("$.detail").value("An unexpected error occurred."));
    }

    // ---- test-only controller ----
    @TestConfiguration
    static class ProbeConfig {
        @Bean
        ProbeController probeController() {
            return new ProbeController();
        }
    }

    @RestController
    @RequestMapping("/probe")
    static class ProbeController {

        record Body(@NotBlank String name) {}

        @GetMapping("/not-found")
        void notFound() { throw new ResourceNotFoundException("Invoice", "123"); }

        @GetMapping("/conflict")
        void conflict() { throw new ConflictException("Illegal state transition"); }

        @GetMapping("/rule")
        void rule() { throw new BusinessRuleException("Overpayment is not allowed"); }

        @GetMapping("/boom")
        void boom() { throw new IllegalStateException("secret internal detail"); }

        @PostMapping("/validate")
        void validate(@Valid @RequestBody Body body) { }
    }
}
