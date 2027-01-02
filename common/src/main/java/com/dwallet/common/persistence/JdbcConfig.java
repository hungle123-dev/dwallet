package com.dwallet.common.persistence;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.support.SQLErrorCodeSQLExceptionTranslator;
import org.springframework.jdbc.support.SQLExceptionTranslator;

import javax.sql.DataSource;

@Configuration
public class JdbcConfig {

    //mặc định JdbcClient không hiểu mã "chờ khóa quá lâu" của PostgreSQL, nên lỗi tạm thời bị trả thành 500
    @Bean
    public SQLExceptionTranslator sqlExceptionTranslator(DataSource dataSource) {
        return new SQLErrorCodeSQLExceptionTranslator(dataSource);
    }

}
