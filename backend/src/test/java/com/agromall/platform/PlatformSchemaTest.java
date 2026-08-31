package com.agromall.platform;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class PlatformSchemaTest {
    @Autowired JdbcTemplate jdbc;

    @Test
    void seedsPlatformAndBackfillsExistingRows() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM platform_business WHERE id=1", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM platform_warehouse WHERE id=1", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT balance FROM platform_fund_account WHERE platform_business_id=1", BigDecimal.class))
                .isEqualByComparingTo("0.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product WHERE owner_type IS NULL OR sale_mode IS NULL", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE seller_type IS NULL", Integer.class)).isZero();
    }
}
