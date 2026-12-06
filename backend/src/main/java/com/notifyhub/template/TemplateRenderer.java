package com.notifyhub.template;

import com.github.mustachejava.DefaultMustacheFactory;
import com.github.mustachejava.Mustache;
import com.github.mustachejava.MustacheException;
import com.github.mustachejava.MustacheFactory;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Replaces {{placeholders}} in a template. Values are NOT HTML-escaped because version 1 sends
 * plain-text emails. Turn escaping back on before you ever send HTML.
 */
@Component
public class TemplateRenderer {

    private final MustacheFactory factory = new DefaultMustacheFactory() {
        @Override
        public void encode(String value, Writer writer) {
            try {
                writer.write(value);
            } catch (IOException e) {
                throw new MustacheException("Could not write template value", e);
            }
        }
    };

    public String render(String template, Map<String, Object> variables) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        Map<String, Object> scope = variables == null ? Map.of() : variables;
        Mustache mustache = factory.compile(new StringReader(template), "template");
        StringWriter out = new StringWriter();
        try {
            mustache.execute(out, scope).flush();
        } catch (IOException e) {
            throw new MustacheException("Could not render template", e);
        }
        return out.toString();
    }
}
