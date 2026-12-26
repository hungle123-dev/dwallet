package com.dwallet.wallet.infrastructure.adapter.web;

import com.dwallet.wallet.api.model.MoneyDTO;
import com.dwallet.wallet.application.domain.model.Currency;
import lombok.experimental.UtilityClass;

@UtilityClass
class MoneyMapper {

    static MoneyDTO toDTO(long amount, Currency currency) {
        return new MoneyDTO().amount(amount).currency(MoneyDTO.CurrencyEnum.valueOf(currency.name()));
    }

}
