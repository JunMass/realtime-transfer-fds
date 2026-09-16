package com.example.realtime.config;

import org.springframework.boot.env.PropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.Resource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** A deliberately small common subset of Compose dotenv and Spring configuration. */
public class SharedEnvPropertySourceLoader implements PropertySourceLoader {

    private static final Pattern ENTRY = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*=[A-Za-z0-9_./:@%+,=!?-]*");

    @Override
    public String[] getFileExtensions() {
        return new String[]{"sharedenv"};
    }

    @Override
    public List<PropertySource<?>> load(String name, Resource resource) throws IOException {
        Map<String, Object> values = new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                if (line.isBlank() || line.stripLeading().startsWith("#")) {
                    continue;
                }
                // Never include the line/value in diagnostics: it may contain credentials.
                if (!ENTRY.matcher(line).matches()) {
                    throw new IOException("Invalid shared .env syntax at line " + number
                            + ": use unquoted KEY=value without spaces, escapes or interpolation");
                }
                int separator = line.indexOf('=');
                String key = line.substring(0, separator);
                if (values.putIfAbsent(key, line.substring(separator + 1)) != null) {
                    throw new IOException("Duplicate shared .env key at line " + number);
                }
            }
        }
        return List.of(new MapPropertySource(name, values));
    }
}
