package be.lafargue.paperless.web;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PresetForm {

    private String name;
    private String description;
    private boolean includeTags = true;
}
