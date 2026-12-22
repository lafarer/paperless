package be.lafargue.paperless.inbox;

import be.lafargue.paperless.config.PaperlessProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

@Component
public class InboxScanScheduler {

    private final InboxScanner scanner;
    private final TaskScheduler taskScheduler;
    private final PaperlessProperties properties;

    public InboxScanScheduler(InboxScanner scanner, TaskScheduler taskScheduler, PaperlessProperties properties) {
        this.scanner = scanner;
        this.taskScheduler = taskScheduler;
        this.properties = properties;
    }

    @PostConstruct
    void start() {
        scanner.scan();
        taskScheduler.scheduleWithFixedDelay(scanner::scan, properties.getInboxScanDelay());
    }
}
