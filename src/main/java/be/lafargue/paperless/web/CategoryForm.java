package be.lafargue.paperless.web;

import be.lafargue.paperless.core.definitions.Category;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CategoryForm {

    private String id;
    private String name;
    private String description;
    private String color;
    private boolean active = true;

    public static CategoryForm from(Category category) {
        CategoryForm form = new CategoryForm();
        form.id = category.id();
        form.name = category.name();
        form.description = category.description();
        form.color = category.color();
        form.active = category.active();
        return form;
    }
}
