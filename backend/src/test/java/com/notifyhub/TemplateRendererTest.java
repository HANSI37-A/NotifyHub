package com.notifyhub;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.notifyhub.template.TemplateRenderer;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateRendererTest {

    private final TemplateRenderer renderer = new TemplateRenderer();

    @Test
    void replacesPlaceholders() {
        String result = renderer.render("Hello {{name}}, stall {{stall}} is confirmed",
                Map.of("name", "Nimal", "stall", "B12"));
        assertEquals("Hello Nimal, stall B12 is confirmed", result);
    }

    @Test
    void doesNotHtmlEscapeValues() {
        assertEquals("Team R&D", renderer.render("Team {{team}}", Map.of("team", "R&D")));
    }

    @Test
    void missingVariablesBecomeEmpty() {
        assertEquals("Hi !", renderer.render("Hi {{name}}!", Map.of()));
    }

    @Test
    void nullOrEmptyTemplateGivesEmptyString() {
        assertEquals("", renderer.render(null, Map.of()));
        assertEquals("", renderer.render("", Map.of()));
    }

    @Test
    void nullVariablesAreAllowed() {
        assertEquals("Plain text", renderer.render("Plain text", null));
    }
}
