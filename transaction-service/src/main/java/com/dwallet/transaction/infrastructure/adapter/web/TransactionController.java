package com.dwallet.transaction.infrastructure.adapter.web;

import com.dwallet.transaction.api.TransactionsApi;
import com.dwallet.transaction.api.model.TransactionDetailDTO;
import com.dwallet.transaction.api.model.TransactionPageDTO;
import com.dwallet.transaction.api.model.TransactionStatusDTO;
import com.dwallet.transaction.api.model.TransactionTypeDTO;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@AllArgsConstructor
public class TransactionController implements TransactionsApi {

    private final TransactionWebAdapter adapter;

    @Override
    public ResponseEntity<TransactionPageDTO> listTransactions(TransactionTypeDTO type, TransactionStatusDTO status,
                                                               LocalDate from, LocalDate to,
                                                               Integer limit, String cursor) {
        return ResponseEntity.ok(adapter.list(
                type == null ? null : type.getValue(),
                status == null ? null : status.getValue(),
                from, to, limit, cursor));
    }

    @Override
    public ResponseEntity<TransactionDetailDTO> getTransaction(UUID id) {
        return adapter.read(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Transaction not found"));
    }

}
