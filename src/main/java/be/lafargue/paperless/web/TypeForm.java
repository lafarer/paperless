package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Type;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TypeForm {

    private String id;
    private String name;
    private String description;
    private String keywordsText;
    private MatchMode mode = MatchMode.ANY;
    private String fileNameTemplate;
    private String preferredDateLabelsText;
    private boolean active = true;

    public static TypeForm from(Type type) {
        TypeForm form = new TypeForm();
        form.id = type.id();
        form.name = type.name();
        form.description = type.description();
        form.keywordsText = String.join(", ", type.keywords().keywords());
        form.mode = type.keywords().mode();
        form.fileNameTemplate = type.fileNameTemplate();
        form.preferredDateLabelsText = String.join(", ", type.preferredDateLabels());
        form.active = type.active();
        return form;
    }
}
