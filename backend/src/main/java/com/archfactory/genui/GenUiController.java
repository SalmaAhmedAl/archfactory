package com.archfactory.genui;

import com.archfactory.web.DemoActorResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/genui/specs")
public class GenUiController {

    private final GenUiService genUi;
    private final DemoActorResolver actors;

    public GenUiController(GenUiService genUi, DemoActorResolver actors) {
        this.genUi = genUi;
        this.actors = actors;
    }

    @PostMapping
    public GenUiModels.SpecView create(
            @Valid @RequestBody GenUiModels.CreateSpecRequest request,
            HttpServletRequest http
    ) {
        return genUi.generate(request.description(), actors.resolve(http));
    }

    @GetMapping
    public List<GenUiModels.SpecView> list() {
        return genUi.list();
    }

    @GetMapping("/{id}")
    public GenUiModels.SpecView get(@PathVariable UUID id) {
        return genUi.get(id);
    }

    @GetMapping("/{id}/versions")
    public List<GenUiModels.SpecView> versions(@PathVariable UUID id) {
        return genUi.versions(id);
    }

    @PostMapping("/{id}/refine")
    public GenUiModels.SpecView refine(
            @PathVariable UUID id,
            @Valid @RequestBody GenUiModels.RefineRequest request,
            HttpServletRequest http
    ) {
        return genUi.refine(id, request.instruction(), actors.resolve(http));
    }
}
