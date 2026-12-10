package com.archfactory.factory;

import com.archfactory.support.ClasspathText;
import org.springframework.stereotype.Component;

@Component
public class AdrTemplateLoader {

    static final String RESOURCE = "templates/adr-template.md";

    public String load() {
        return ClasspathText.read(RESOURCE);
    }
}
