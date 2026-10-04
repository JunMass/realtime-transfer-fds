package com.example.realtime.security;

import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import java.lang.annotation.*;

/** Controller contracts use an authorized operator; real credentials are tested separately. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(DemoSecurityConfiguration.class)
@TestPropertySource(properties = {
        "app.security.reader-token-sha256=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        "app.security.operator-token-sha256=bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
})
@WithMockUser(roles = "OPERATOR")
public @interface OperatorApiTest { }
