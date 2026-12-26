package com.dwallet.user.application.domain.model;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDate;
import java.util.UUID;

@Value
@Builder
public class User {

    //trùng với id tài khoản bên Keycloak
    UUID id;

    String email;

    String phoneNumber;

    String fullName;

    LocalDate dateOfBirth;

    KycStatus kycStatus;

}
