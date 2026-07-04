package com.mapmosire.generator;

import com.mapmosire.model.TerraUnit;
import java.util.List;

/** Result of a continent generation run. */
public record GeneratedMap(
    GenerationConfig config,
    List<TerraUnit> terraUnits,
    float seaLevel,
    int oceanCount,
    int landCount
) {}
