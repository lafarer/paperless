package be.lafargue.paperless.inbox;

import java.util.List;

public interface InboxScanListener {

    void onScanCompleted(List<InboxDocument> documents);
}
