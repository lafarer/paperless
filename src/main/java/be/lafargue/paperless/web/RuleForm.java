package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Rule;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class RuleForm {

    private String id;
    private String name;
    private String description;
    private List<String> typeIds = new ArrayList<>();
    private List<String> additionalCategoryIds = new ArrayList<>();
    private String path;
    private String fileNameTemplate;
    private String preferredDateLabel;
    private boolean active = true;

    public static RuleForm from(Rule rule) {
        RuleForm form = new RuleForm();
        form.id = rule.id();
        form.name = rule.name();
        form.description = rule.description();
        form.typeIds = new ArrayList<>(rule.typeIds());
        form.additionalCategoryIds = new ArrayList<>(rule.additionalCategoryIds());
        form.path = rule.path();
        form.fileNameTemplate = rule.fileNameTemplate();
        form.preferredDateLabel = rule.preferredDateLabel();
        form.active = rule.active();
        return form;
    }
}
