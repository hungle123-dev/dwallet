package com.dwallet.common.event.inbox;

import com.dwallet.common.event.KafkaLogConfig;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.TransactionException;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.FixedBackOff;

@Slf4j
@Configuration
@EnableScheduling
@Import(KafkaLogConfig.class)
public class InboxConfig {

    //database chưa sẵn sàng thì chờ tới khi được, message không có lỗi gì
    private static final BackOff WAIT_FOR_DATABASE = new FixedBackOff(2_000, FixedBackOff.UNLIMITED_ATTEMPTS);

    /**
     * Mỗi service một DLT: topic có nhiều bên đọc mà chung DLT thì không biết message hỏng ở service nào.
     */
    public static String deadLetterTopic(String topic, String service) {
        return topic + "." + service + ".dlt";
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate,
                                                 @Value("${spring.application.name}") String service) {
        //partition -1: để Kafka tự chọn
        var deadLetter = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, exception) -> new TopicPartition(deadLetterTopic(record.topic(), service), -1));
        var handler = new DefaultErrorHandler((record, exception) -> {
            //chỉ ghi loại lỗi, vì nội dung lỗi có thể chứa dữ liệu của message
            log.error("Moving {}-{}@{} to the dead letter topic: {}", record.topic(), record.partition(),
                    record.offset(), NestedExceptionUtils.getMostSpecificCause(exception).getClass().getSimpleName());
            deadLetter.accept(record, exception);
        }, new FixedBackOff(1_000, 3));
        handler.addNotRetryableExceptions(InvalidEventException.class);
        handler.setBackOffFunction((record, exception) -> isDatabaseUnavailable(exception) ? WAIT_FOR_DATABASE : null);
        return handler;
    }

    private static boolean isDatabaseUnavailable(Throwable exception) {
        for (var cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof TransientDataAccessException
                    || cause instanceof DataAccessResourceFailureException
                    || cause instanceof TransactionException) {
                return true;
            }
        }
        return false;
    }

}
