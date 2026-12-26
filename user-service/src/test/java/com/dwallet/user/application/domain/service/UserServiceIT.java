package com.dwallet.user.application.domain.service;

import com.dwallet.user.AbstractIT;
import com.dwallet.user.application.domain.model.OnboardingResult;
import org.junit.jupiter.api.RepeatedTest;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;

class UserServiceIT extends AbstractIT {

    @RepeatedTest(20)
    void shouldCreateOnlyOneProfileWhenOnboardedManyTimesAtOnce() throws Exception {
        //given user
        var newUser = newUser();

        //when user is onboarded many times at once
        var start = new CountDownLatch(1);
        var results = new ArrayList<OnboardingResult>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<OnboardingResult>>();
            for (int i = 0; i < 10; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return userService.onboard(newUser);
                }));
            }
            start.countDown();
            for (var future : futures) {
                results.add(future.get(30, SECONDS));
            }
        }

        //then profile is created once and everyone gets the same one
        assertEquals(1, results.stream().filter(OnboardingResult::created).count());
        assertEquals(1, results.stream().map(OnboardingResult::user).distinct().count());
    }

}
