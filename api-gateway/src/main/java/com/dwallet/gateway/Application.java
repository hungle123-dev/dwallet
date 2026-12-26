package com.dwallet.gateway;

import org.springframework.boot.autoconfigure.SpringBootApplication;

import static org.springframework.boot.SpringApplication.run;

@SpringBootApplication(scanBasePackages = {
        "com.dwallet.gateway",
        "com.dwallet.common.exception",
        "com.dwallet.common.security"
})
public class Application {

    public static void main(String[] args) {
        run(Application.class, args);
    }

}
