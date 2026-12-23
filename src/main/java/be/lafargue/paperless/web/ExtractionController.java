package be.lafargue.paperless.web;

import be.lafargue.paperless.extraction.ExtractionProgressBroadcaster;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Controller
@RequestMapping("/inbox/progress")
public class ExtractionController {

    private final ExtractionProgressBroadcaster broadcaster;

    public ExtractionController(ExtractionProgressBroadcaster broadcaster) {
        this.broadcaster = broadcaster;
    }

    @GetMapping("/events")
    public SseEmitter events() {
        return broadcaster.subscribe();
    }
}
