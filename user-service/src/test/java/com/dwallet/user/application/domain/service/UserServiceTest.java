package com.dwallet.user.application.domain.service;

import com.dwallet.user.application.domain.model.KycStatus;
import com.dwallet.user.application.domain.model.NewUser;
import com.dwallet.user.application.domain.model.ProfileUpdate;
import com.dwallet.user.application.domain.model.User;
import com.dwallet.user.application.exception.InvalidDateOfBirthException;
import com.dwallet.user.application.exception.NameVerifiedException;
import com.dwallet.user.application.exception.NotOnboardedException;
import com.dwallet.user.application.port.UserEventPort;
import com.dwallet.user.application.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {

    private final UserRepositoryPort port = mock(UserRepositoryPort.class);

    private final UserEventPort eventPort = mock(UserEventPort.class);

    //ở Việt Nam đã là 00:30 ngày 01/03
    private final Clock clock = Clock.fixed(Instant.parse("2026-02-28T17:30:00Z"), ZoneOffset.UTC);

    private final UserService service = new UserService(port, eventPort, clock);

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldReturnProfileAndWhetherItWasCreated(boolean created) {
        //given user
        var newUser = new NewUser(UUID.randomUUID(), "alice@example.com", "+84900000001", "Alice");
        var user = User.builder().id(newUser.id()).build();
        when(port.createIfAbsent(newUser)).thenReturn(created);
        when(port.read(newUser.id())).thenReturn(Optional.of(user));

        //when user is onboarded
        var result = service.onboard(newUser);

        //then profile is returned
        assertEquals(user, result.user());
        assertEquals(created, result.created());

        //and only a new profile is announced
        verify(eventPort, times(created ? 1 : 0)).userRegistered(newUser.id());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1899-12-31", "2026-03-01", "2030-01-01"})
    void shouldRejectImpossibleDateOfBirth(LocalDate dateOfBirth) {
        var update = new ProfileUpdate(UUID.randomUUID(), null, dateOfBirth);

        assertThrows(InvalidDateOfBirthException.class, () -> service.update(update));
        verify(port, never()).update(update);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1900-01-01", "2026-02-28"})
    void shouldAcceptPastDateOfBirth(LocalDate dateOfBirth) {
        var update = new ProfileUpdate(UUID.randomUUID(), null, dateOfBirth);
        var user = User.builder().id(update.userId()).build();
        when(port.lock(update.userId())).thenReturn(Optional.of(user));
        when(port.read(update.userId())).thenReturn(Optional.of(user));

        assertEquals(user, service.update(update));
        verify(port).update(update);
    }

    @Test
    void shouldNotRenameVerifiedUser() {
        //given verified user
        var user = User.builder().id(UUID.randomUUID()).kycStatus(KycStatus.VERIFIED).build();
        when(port.lock(user.getId())).thenReturn(Optional.of(user));
        when(port.read(user.getId())).thenReturn(Optional.of(user));

        //when name is changed, then it is rejected
        var rename = new ProfileUpdate(user.getId(), "Someone Else", null);
        assertThrows(NameVerifiedException.class, () -> service.update(rename));
        verify(port, never()).update(rename);

        //and date of birth can still be changed
        var update = new ProfileUpdate(user.getId(), null, LocalDate.of(1995, 4, 20));
        service.update(update);
        verify(port).update(update);
    }

    @Test
    void shouldFindUserByPhoneNumberWithMaskedName() {
        var user = User.builder().id(UUID.randomUUID()).fullName("Nguyễn Văn An").kycStatus(KycStatus.NONE).build();
        when(port.readByPhoneNumber("+84900000001")).thenReturn(Optional.of(user));

        var found = service.findByPhoneNumber("+84900000001");

        assertEquals("Nguyễn V*** An", found.orElseThrow().maskedName());
    }

    @Test
    void shouldNotReadUserThatIsNotOnboarded() {
        //given unknown user
        var id = UUID.randomUUID();
        when(port.read(id)).thenReturn(Optional.empty());

        //when profile is read, then it is not found
        assertThrows(NotOnboardedException.class, () -> service.read(id));
    }

}
