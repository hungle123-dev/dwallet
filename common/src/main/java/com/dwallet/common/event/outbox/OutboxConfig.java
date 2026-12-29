package com.dwallet.common.event.outbox;

import com.dwallet.common.event.KafkaLogConfig;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@Import(KafkaLogConfig.class)
public class OutboxConfig {

}
