package com.fundflow.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/** The whole application against a real PostgreSQL. Tests are not transactional: each request commits, as in production. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = "fundflow.outbox-worker=false")
@AutoConfigureMockMvc
@Import({PostgresContainer.class, TestData.class, Api.class})
public @interface IntegrationTest {
}
