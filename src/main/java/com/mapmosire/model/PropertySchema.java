package com.mapmosire.model;

import java.util.Collections;
import java.util.List;

/**
 * A typed field definition — part of the map's property schema.
 * Analogous to LDtk's "field definition" or Tiled's custom property types.
 */
public record PropertySchema(
        String id,
        String name,
        PropertyType type,
        String defaultValue,
        List<String> enumValues
) {
    public PropertySchema {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id must not be blank");
        if (name == null) name = id;
        if (defaultValue == null) defaultValue = "";
        if (enumValues == null) enumValues = Collections.emptyList();
    }

    /** Parse a raw string value into the typed Java object. */
    public Object parseValue(String raw) {
        if (raw == null || raw.isEmpty()) raw = defaultValue;
        return switch (type) {
            case INT -> Integer.parseInt(raw);
            case FLOAT -> Double.parseDouble(raw);
            case STRING -> raw;
            case BOOL -> Boolean.parseBoolean(raw);
        };
    }
}
