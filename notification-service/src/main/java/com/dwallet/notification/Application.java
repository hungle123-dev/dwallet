package com.dwallet.notification;

import com.dwallet.common.event.inbox.EventReader;
import com.dwallet.common.event.inbox.InboxConfig;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

import static org.springframework.boot.SpringApplication.run;

@SpringBootApplication(scanBasePackages = {
        "com.dwallet.notification",
        "com.dwallet.common.exception",
        "com.dwallet.common.security"
})
//không quét cả package inbox: bảng notifications đã chống xử lý trùng, không cần processed_events
@Import({EventReader.class, InboxConfig.class})
public class Application {

    public static void main(String[] args) {
        run(Application.class, args);
    }

}
