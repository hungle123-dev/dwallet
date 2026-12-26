package com.dwallet.common.security;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CurrentUser {

    //id lấy từ token (claim "sub"), không bao giờ lấy từ dữ liệu client gửi lên
    public UUID id() {
        var subject = SecurityContextHolder.getContext().getAuthentication().getName();
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException e) {
            throw new InvalidBearerTokenException("Token subject is not a user id", e);
        }
    }

    //trống nếu token không có claim này
    public String claim(String name) {
        var token = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return token.getClaimAsString(name);
    }

}
