package com.dwallet.wallet;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import static org.springframework.boot.SpringApplication.run;

@SpringBootApplication(scanBasePackages = {
        "com.dwallet.wallet",
        "com.dwallet.common.exception",
        "com.dwallet.common.persistence",
        "com.dwallet.common.security",
        "com.dwallet.common.time",
        "com.dwallet.common.event.inbox",
        "com.dwallet.common.event.outbox"
})
@OpenAPIDefinition(info = @Info(title = "Wallet API", version = "1.0.0"))
public class Application {

    public static void main(String[] args) {
        run(Application.class, args);
    }

}
