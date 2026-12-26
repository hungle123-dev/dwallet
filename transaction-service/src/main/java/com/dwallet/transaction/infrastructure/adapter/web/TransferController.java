package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.transaction.api.TransfersApi;
import com.dwallet.transaction.api.model.TransactionDTO;
import com.dwallet.transaction.api.model.TransferRequestDTO;
import com.dwallet.transaction.application.domain.model.TransactionStatus;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;
import static org.springframework.http.HttpStatus.ACCEPTED;
import static org.springframework.http.HttpStatus.OK;

@RestController
@AllArgsConstructor
public class TransferController implements TransfersApi {

    private final TransferWebAdapter adapter;

    @Override
    public ResponseEntity<TransactionDTO> transfer(TransferRequestDTO request, UUID idempotencyKey) {
        var transfer = adapter.transfer(idempotencyKey, request);
        //chưa biết kết quả thì báo đã nhận, client hỏi lại sau
        var status = TransactionStatus.PROCESSING.name().equals(transfer.getStatus()) ? ACCEPTED : OK;
        return ResponseEntity.status(status).body(transfer);
    }

}
