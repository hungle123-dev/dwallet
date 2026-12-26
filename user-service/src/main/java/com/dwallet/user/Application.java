package com.dwallet.user;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import static org.springframework.boot.SpringApplication.run;

@SpringBootApplication(scanBasePackages = {"com.dwallet.user", "com.dwallet.common"})
@OpenAPIDefinition(info = @Info(title = "User API", version = "1.0.0"))
public class Application {

    public static void main(String[] args) {
        run(Application.class, args);
    }

}
