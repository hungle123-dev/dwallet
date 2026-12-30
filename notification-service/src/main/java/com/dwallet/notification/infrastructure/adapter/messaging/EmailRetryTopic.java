package com.dwallet.notification.infrastructure.adapter.messaging;

import com.dwallet.common.event.inbox.InvalidEventException;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.kafka.retrytopic.SameIntervalTopicReuseStrategy;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Gửi lại sau 1, 5 và 25 phút qua các topic riêng, nên email lỗi không chặn event sau. Hết lượt thì vào DLT.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@RetryableTopic(
        attempts = "4",
        backOff = @BackOff(
                delayString = "${dwallet.retry.first-delay}",
                multiplier = 5,
                maxDelayString = "${dwallet.retry.max-delay}"),
        //message sai khuôn thì vào thẳng DLT
        exclude = InvalidEventException.class,
        traversingCauses = "true",
        retryTopicSuffix = ".retry",
        dltTopicSuffix = EmailRetryTopic.DEAD_LETTER_SUFFIX,
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
        //luôn đủ ba topic, dù cấu hình làm hai lần chờ bằng nhau
        sameIntervalTopicReuseStrategy = SameIntervalTopicReuseStrategy.MULTIPLE_TOPICS,
        //lỗi khi xử lý DLT thì chỉ ghi log, không gửi lại vào chính DLT
        dltStrategy = DltStrategy.FAIL_ON_ERROR)
public @interface EmailRetryTopic {

    String DEAD_LETTER_SUFFIX = ".notification-service.dlt";

}
