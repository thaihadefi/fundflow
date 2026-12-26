package com.fundflow.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.fundflow.security.CurrentUser;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Sends JSON requests as a given user. */
public class Api {

    private final MockMvc mvc;

    public Api(MockMvc mvc) {
        this.mvc = mvc;
    }

    public ResultActions get(CurrentUser as, String path) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get("/api/v1" + path).with(user(as)));
    }

    public ResultActions post(CurrentUser as, String path, String json) throws Exception {
        return send(HttpMethod.POST, as, path, json, null);
    }

    public ResultActions put(CurrentUser as, String path, String json) throws Exception {
        return send(HttpMethod.PUT, as, path, json, null);
    }

    public ResultActions postWithKey(CurrentUser as, String path, String json, String idempotencyKey) throws Exception {
        return send(HttpMethod.POST, as, path, json, idempotencyKey);
    }

    private ResultActions send(HttpMethod method, CurrentUser as, String path, String json, String key) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, "/api/v1" + path)
                .with(user(as)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mvc.perform(request);
    }
}
