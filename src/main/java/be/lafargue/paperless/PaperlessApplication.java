package be.lafargue.paperless;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * {@code @EnableScheduling} est nécessaire même si rien n'utilise {@code @Scheduled} ici :
 * Spring Boot ne fabrique un bean {@link org.springframework.scheduling.TaskScheduler}
 * auto-configuré (utilisé par {@link be.lafargue.paperless.inbox.InboxScanScheduler}) que si
 * cette annotation est présente.
 */
@SpringBootApplication
@EnableScheduling
public class PaperlessApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaperlessApplication.class, args);
    }
}
