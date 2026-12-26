package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.api.model.MoneyDTO;
import com.dwallet.wallet.api.model.PostingRequestDTO;
import com.dwallet.wallet.application.domain.model.Topup;
import com.dwallet.wallet.application.domain.model.Transfer;
import com.dwallet.wallet.application.exception.InvalidPostingException;
import com.dwallet.wallet.application.port.PostingWebPort;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.dwallet.wallet.api.model.PostingRequestDTO.PostingTypeEnum.TOPUP_CREDIT;
import static com.dwallet.wallet.api.model.PostingRequestDTO.PostingTypeEnum.TRANSFER;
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
    void shouldRequireCounterpartyForTransfer() {
        //given transfer request without counterparty
        var request = request(TRANSFER, null);

        //when it is posted, then it is rejected
        assertThrows(InvalidPostingException.class, () -> adapter.post(request));
        verifyNoInteractions(port);
    }

    @Test
    void shouldNotAcceptCounterpartyForTopup() {
        //given topup request with counterparty
        var request = request(TOPUP_CREDIT, COUNTERPARTY_ID);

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
                .amount(new MoneyDTO().amount(50_000L).currency(MoneyDTO.CurrencyEnum.VND))
                .description("note");
    }

}
