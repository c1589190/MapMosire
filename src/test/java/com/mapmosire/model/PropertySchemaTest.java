package com.mapmosire.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PropertySchemaTest {

    @Test
    void parseInt() {
        PropertySchema schema = new PropertySchema("pop", "人口", PropertyType.INT, "0", null);
        assertThat(schema.parseValue("42")).isEqualTo(42);
        assertThat(schema.parseValue(null)).isEqualTo(0);
    }

    @Test
    void parseFloat() {
        PropertySchema schema = new PropertySchema("rate", "比率", PropertyType.FLOAT, "0.5", null);
        assertThat(schema.parseValue("3.14")).isEqualTo(3.14);
    }

    @Test
    void parseString() {
        PropertySchema schema = new PropertySchema("name", "名称", PropertyType.STRING, "", null);
        assertThat(schema.parseValue("北京")).isEqualTo("北京");
    }

    @Test
    void parseBool() {
        PropertySchema schema = new PropertySchema("active", "是否启用", PropertyType.BOOL, "false", null);
        assertThat(schema.parseValue("true")).isEqualTo(true);
        assertThat(schema.parseValue("false")).isEqualTo(false);
        assertThat(schema.parseValue(null)).isEqualTo(false);
    }

    @Test
    void blankIdThrows() {
        assertThatThrownBy(() -> new PropertySchema("", "x", PropertyType.INT, "0", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PropertySchema("  ", "x", PropertyType.INT, "0", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nameDefaultsToId() {
        PropertySchema schema = new PropertySchema("foo", null, PropertyType.STRING, "", null);
        assertThat(schema.name()).isEqualTo("foo");
    }
}
