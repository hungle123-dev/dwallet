package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.api.model.MoneyDTO;
import com.dwallet.wallet.api.model.PostingRequestDTO;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Transfer;
import com.dwallet.wallet.application.domain.model.Withdrawal;
import com.dwallet.wallet.application.exception.InvalidPostingException;
import com.dwallet.wallet.application.port.PostingWebPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.UUID;

import static com.dwallet.wallet.api.model.PostingRequestDTO.PostingTypeEnum.TOPUP_CREDIT;
import static com.dwallet.wallet.api.model.PostingRequestDTO.PostingTypeEnum.TRANSFER;
import static com.dwallet.wallet.api.model.PostingRequestDTO.PostingTypeEnum.WITHDRAW_HOLD;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class PostingWebAdapterTest {

    private static final UUID REFERENCE_ID = UUID.randomUUID();

    private static final UUID OWNER_ID = UUID.randomUUID();

    private static final UUID COUNTERPARTY_ID = UUID.randomUUID();

    private final PostingWebPort port = mock(PostingWebPort.class);

    private final PostingWebAdapter adapter = new PostingWebAdapter(port);

    @Test
    void shouldPostTransfer() {
        //given transfer request
        var request = request(TRANSFER, COUNTERPARTY_ID);

        //when it is posted
        adapter.post(request);

        //then money goes from owner to counterparty
        verify(port).transfer(new Transfer(REFERENCE_ID, OWNER_ID, COUNTERPARTY_ID, 50_000, "note"));
    }

    @Test
    void shouldPostTopup() {
        //given topup request
        var request = request(TOPUP_CREDIT, null);

        //when it is posted
        adapter.post(request);

        //then money goes to owner
        verify(port).topup(new Topup(REFERENCE_ID, OWNER_ID, 50_000, "note"));
    }

    @Test
    void shouldHoldWithdrawal() {
        //given withdrawal request with fee
        var request = request(WITHDRAW_HOLD, null).fee(money(3_300));

        //when it is posted
        adapter.post(request);

        //then amount and fee are held
        verify(port).holdWithdrawal(new Withdrawal(REFERENCE_ID, OWNER_ID, 50_000, 3_300, "note"));
    }

    @Test
    void shouldTreatMissingFeeAsZero() {
        //given withdrawal request without fee
        var request = request(WITHDRAW_HOLD, null);

        //when it is posted
        adapter.post(request);

        //then only amount is held
        verify(port).holdWithdrawal(new Withdrawal(REFERENCE_ID, OWNER_ID, 50_000, 0, "note"));
    }

    @Test
    void shouldAcceptFeeOnlyForWithdrawal() {
        //given transfer and topup with fee
        var transfer = request(TRANSFER, COUNTERPARTY_ID).fee(money(3_300));
        var topup = request(TOPUP_CREDIT, null).fee(money(3_300));

        //when they are posted, then they are rejected
        assertThrows(InvalidPostingException.class, () -> adapter.post(transfer));
        assertThrows(InvalidPostingException.class, () -> adapter.post(topup));
        verifyNoInteractions(port);
    }

    @Test
    void shouldRequireCounterpartyForTransfer() {
        //given transfer request without counterparty
        var request = request(TRANSFER, null);

        //when it is posted, then it is rejected
        assertThrows(InvalidPostingException.class, () -> adapter.post(request));
        verifyNoInteractions(port);
    }

    @ParameterizedTest
    @EnumSource(names = "TRANSFER", mode = EnumSource.Mode.EXCLUDE)
    void shouldAcceptCounterpartyOnlyForTransfer(PostingRequestDTO.PostingTypeEnum type) {
        //given request of another type with counterparty
        var request = request(type, COUNTERPARTY_ID);

        //when it is posted, then it is rejected
        assertThrows(InvalidPostingException.class, () -> adapter.post(request));
        verifyNoInteractions(port);
    }

    private PostingRequestDTO request(PostingRequestDTO.PostingTypeEnum type, UUID counterpartyId) {
        return new PostingRequestDTO()
                .referenceId(REFERENCE_ID)
                .postingType(type)
                .ownerId(OWNER_ID)
                .counterpartyOwnerId(counterpartyId)
                .amount(money(50_000))
                .description("note");
    }

    private MoneyDTO money(long amount) {
        return new MoneyDTO().amount(amount).currency(MoneyDTO.CurrencyEnum.VND);
    }

}
