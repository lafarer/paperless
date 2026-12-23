package be.lafargue.paperless.web;

import be.lafargue.paperless.archive.ValidationService;
import be.lafargue.paperless.config.PaperlessProperties;
import be.lafargue.paperless.core.document.SupportedFormat;
import be.lafargue.paperless.extraction.ExtractionQueue;
import be.lafargue.paperless.extraction.ExtractionTask;
import be.lafargue.paperless.extraction.TesseractAvailabilityChecker;
import be.lafargue.paperless.inbox.InboxDocument;
import be.lafargue.paperless.inbox.InboxFiles;
import be.lafargue.paperless.inbox.InboxScanner;
import be.lafargue.paperless.inbox.PathEscapesInboxException;
import be.lafargue.paperless.storage.AnalysisStore;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

@Controller
@RequestMapping("/inbox")
public class InboxController {

    private final InboxScanner scanner;
    private final InboxFiles inboxFiles;
    private final PaperlessProperties properties;
    private final AnalysisStore analysisStore;
    private final ExtractionQueue extractionQueue;
    private final ExtractionTask extractionTask;
    private final TesseractAvailabilityChecker tesseractAvailabilityChecker;
    private final ValidationService validationService;

    public InboxController(InboxScanner scanner, InboxFiles inboxFiles, PaperlessProperties properties,
                            AnalysisStore analysisStore, ExtractionQueue extractionQueue,
                            ExtractionTask extractionTask, TesseractAvailabilityChecker tesseractAvailabilityChecker,
                            ValidationService validationService) {
        this.scanner = scanner;
        this.inboxFiles = inboxFiles;
        this.properties = properties;
        this.analysisStore = analysisStore;
        this.extractionQueue = extractionQueue;
        this.extractionTask = extractionTask;
        this.tesseractAvailabilityChecker = tesseractAvailabilityChecker;
        this.validationService = validationService;
    }

    @GetMapping
    public String index(Model model) {
        populateList(model);
        return "inbox/index";
    }

    @GetMapping("/documents")
    public String documents(Model model) {
        populateList(model);
        return "inbox/documents :: list";
    }

    @GetMapping("/{documentId}")
    public String document(@PathVariable String documentId, Model model) {
        InboxDocument found = findOrThrow(documentId);
        model.addAttribute("document", InboxDocumentView.of(found, analysisStore, extractionQueue));
        if (found.format() instanceof SupportedFormat) {
            Path preview = validationService.previewRelativePath(found);
            model.addAttribute("proposedArchivePath", toDisplayPath(preview));
        }
        return "inbox/document";
    }

    @GetMapping("/{documentId}/content")
    public ResponseEntity<InputStreamResource> content(@PathVariable String documentId) throws IOException {
        Path relativePath = DocumentId.decode(documentId);
        InboxDocument found = scanner.find(relativePath).orElseThrow(DocumentNotFoundException::new);
        if (!(found.format() instanceof SupportedFormat supported)) {
            throw new DocumentNotFoundException();
        }

        InputStreamResource body = new InputStreamResource(inboxFiles.openStream(relativePath));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(supported.format().contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(found.fileName()).build().toString())
                .body(body);
    }

    @DeleteMapping("/{documentId}")
    public String delete(@PathVariable String documentId,
                          @RequestHeader(value = "HX-Target", required = false) String hxTarget,
                          HttpServletResponse response,
                          Model model) throws IOException {
        Path relativePath = DocumentId.decode(documentId);
        findOrThrow(documentId);

        inboxFiles.delete(relativePath);
        scanner.scan();

        if (!"inbox-list".equals(hxTarget)) {
            response.setHeader("HX-Redirect", "/inbox");
        }
        populateList(model);
        return "inbox/documents :: list";
    }

    @PostMapping("/{documentId}/validate")
    public String validate(@PathVariable String documentId,
                            @RequestHeader(value = "HX-Target", required = false) String hxTarget,
                            HttpServletResponse response,
                            Model model) throws IOException {
        InboxDocument document = findOrThrow(documentId);
        if (!(document.format() instanceof SupportedFormat)) {
            throw new DocumentNotFoundException();
        }

        validationService.validate(document);
        scanner.scan();

        if (!"inbox-list".equals(hxTarget)) {
            response.setHeader("HX-Redirect", "/inbox");
        }
        populateList(model);
        return "inbox/documents :: list";
    }

    @PostMapping("/tesseract-recheck")
    public String recheckTesseract(Model model) {
        tesseractAvailabilityChecker.recheckNow();
        populateList(model);
        return "inbox/documents :: list";
    }

    @PostMapping("/{documentId}/reanalyze")
    public String reanalyze(@PathVariable String documentId) {
        InboxDocument document = findOrThrow(documentId);

        analysisStore.delete(document.contentHash());
        extractionQueue.submit(document.contentHash(), () -> extractionTask.run(document));

        return "redirect:/inbox/" + documentId;
    }

    private static String toDisplayPath(Path relativePath) {
        return relativePath.toString().replace(java.io.File.separatorChar, '/');
    }

    private InboxDocument findOrThrow(String documentId) {
        Path relativePath = DocumentId.decode(documentId);
        return scanner.find(relativePath).orElseThrow(DocumentNotFoundException::new);
    }

    private void populateList(Model model) {
        List<InboxDocumentView> documents = scanner.currentDocuments().stream()
                .map(document -> InboxDocumentView.of(document, analysisStore, extractionQueue))
                .toList();
        model.addAttribute("documents", documents);
        model.addAttribute("scanDelaySeconds", properties.getInboxScanDelay().toSeconds());
        model.addAttribute("tesseractStatus", tesseractAvailabilityChecker.currentStatus());
    }

    @ExceptionHandler(DocumentNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void handleNotFound() {
    }

    @ExceptionHandler({IllegalArgumentException.class, PathEscapesInboxException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public void handleBadRequest() {
    }
}
