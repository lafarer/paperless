package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.MatchMode;
import be.lafargue.paperless.core.definitions.Tag;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TagForm {

    private String id;
    private String name;
    private String description;
    private String categoryId;
    private String searchValuesText;
    private MatchMode mode = MatchMode.ANY;
    private boolean active = true;

    public static TagForm from(Tag tag) {
        TagForm form = new TagForm();
        form.id = tag.id();
        form.name = tag.name();
        form.description = tag.description();
        form.categoryId = tag.categoryId();
        form.searchValuesText = String.join(", ", tag.searchValues().keywords());
        form.mode = tag.searchValues().mode();
        form.active = tag.active();
        return form;
    }
}
