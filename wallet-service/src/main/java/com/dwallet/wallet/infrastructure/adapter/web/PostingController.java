package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.api.PostingsApi;
import com.dwallet.wallet.api.model.PostingDTO;
import com.dwallet.wallet.api.model.PostingRequestDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;

@RestController
@AllArgsConstructor
public class PostingController implements PostingsApi {

    private final PostingWebAdapter adapter;

    @Override
    public ResponseEntity<PostingDTO> postPosting(PostingRequestDTO request) {
        var result = adapter.post(request);
        return ResponseEntity
                .status(result.created() ? CREATED : OK)
                .body(adapter.toDTO(result.transaction()));
    }

}
