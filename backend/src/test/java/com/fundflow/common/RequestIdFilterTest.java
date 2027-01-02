package com.fundflow.common;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void clearsIdEvenAfterFailure(boolean fail) throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Request-ID", "test-123");
        var response = new MockHttpServletResponse();
        try {
            new RequestIdFilter().doFilter(request, response, (req, res) -> {
                assertEquals("test-123", MDC.get("requestId"));
                assertEquals("test-123", response.getHeader("X-Request-ID"));
                if (fail) throw new IOException("chain failed");
            });
            assertFalse(fail);
        } catch (IOException e) {
            assertTrue(fail);
            assertEquals("chain failed", e.getMessage());
        }
        assertNull(MDC.get("requestId"));
    }

    @Test
    void keepsRequestIdDuringErrorDispatch() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Request-ID", "test-123");
        request.setDispatcherType(DispatcherType.ERROR);
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/api/v1/funds");
        new RequestIdFilter().doFilter(request, new MockHttpServletResponse(), (req, res) ->
                assertEquals("test-123", MDC.get("requestId")));
        assertNull(MDC.get("requestId"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bad\nid", "12345678901234567890123456789012345678901234567890123456789012345"})
    void replacesInvalidIds(String input) throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Request-ID", input);
        var response = new MockHttpServletResponse();
        new RequestIdFilter().doFilter(request, response, (req, res) -> {
            String id = MDC.get("requestId");
            assertNotEquals(input, id);
            assertTrue(id.matches("[A-Za-z0-9-]{1,64}"));
            assertEquals(id, response.getHeader("X-Request-ID"));
        });
        assertNull(MDC.get("requestId"));
    }
}
