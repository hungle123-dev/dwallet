package com.dwallet.simulator.infrastructure.adapter.web;

import com.dwallet.simulator.config.SimulatorProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Component
@AllArgsConstructor
public class ApiKeyInterceptor implements HandlerInterceptor {

    private static final String HEADER = "X-Api-Key";

    private final SimulatorProperties properties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        var key = request.getHeader(HEADER);
        if (key == null || !isCorrect(key)) {
            throw new ResponseStatusException(UNAUTHORIZED, "API key is missing or wrong");
        }
        return true;
    }

    //thời gian so sánh không phụ thuộc vào số ký tự đúng
    private boolean isCorrect(String key) {
        return MessageDigest.isEqual(
                key.getBytes(StandardCharsets.UTF_8), properties.apiKey().getBytes(StandardCharsets.UTF_8));
    }

}
