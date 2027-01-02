package com.dwallet.notification;

import com.dwallet.common.event.KafkaLogConfig;
import com.dwallet.common.event.inbox.EventReader;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

import static org.springframework.boot.SpringApplication.run;

@SpringBootApplication(scanBasePackages = {
        "com.dwallet.notification",
        "com.dwallet.common.exception",
        "com.dwallet.common.security",
        "com.dwallet.common.time"
})
//không quét cả package inbox: bảng notifications đã chống xử lý trùng, không cần processed_events;
//lỗi thì gửi lại qua retry topic, không dùng InboxConfig
@Import({EventReader.class, KafkaLogConfig.class})
public class Application {

    public static void main(String[] args) {
        run(Application.class, args);
    }

}
