package com.dwallet.wallet;

import org.junit.jupiter.api.AfterEach;

import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class AbstractLedgerIT extends AbstractIT {

    @AfterEach
    void shouldKeepLedgerBalanced() {
        //all balances add up to zero
        assertEquals(0L, jdbcTemplate.queryForObject("SELECT sum(balance) FROM accounts", Long.class));

        //every posting debits as much as it credits
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM (SELECT transaction_id FROM ledger_entries GROUP BY transaction_id
                    HAVING sum(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END) <> 0) unbalanced
                """, Integer.class));

        //and every balance equals the sum of its entries
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM accounts a WHERE a.balance <> (
                    SELECT coalesce(sum(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END), 0)
                    FROM ledger_entries e WHERE e.account_id = a.id)
                """, Integer.class));
    }

}
