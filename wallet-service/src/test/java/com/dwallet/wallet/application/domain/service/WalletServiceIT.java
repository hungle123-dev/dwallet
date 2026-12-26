package com.dwallet.wallet.application.domain.service;

import com.dwallet.wallet.AbstractIT;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WalletServiceIT extends AbstractIT {

    @Test
    void shouldOpenOnlyOneWalletWhenRequestedManyTimesAtOnce() throws Exception {
        //given user
        var ownerId = UUID.randomUUID();

        //when wallet is requested many times at once
        var tasks = new ArrayList<Callable<UUID>>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> walletService.open(ownerId).getId());
        }

        //then everyone gets the same wallet
        assertEquals(1, runTogether(tasks).stream().distinct().count());
    }

}
