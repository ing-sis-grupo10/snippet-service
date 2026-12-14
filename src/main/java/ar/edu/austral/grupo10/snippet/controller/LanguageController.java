package ar.edu.austral.grupo10.snippet.controller;

import ar.edu.austral.grupo10.snippet.client.LanguageInfo;
import ar.edu.austral.grupo10.snippet.client.Languages;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Los lenguajes y versiones que se pueden elegir, para que la UI tampoco los tenga fijos.
@RestController
@RequestMapping("/languages")
public class LanguageController {

    private final Languages languages;

    public LanguageController(Languages languages) {
        this.languages = languages;
    }

    @GetMapping
    public List<LanguageInfo> list() {
        return languages.available();
    }
}
