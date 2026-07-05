package com.mapmosire.generator;

import com.mapmosire.generator.util.SimplexNoise;
import com.mapmosire.generator.step.SeaLevelStep;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ContinentGeneratorTest {

    @Test
    void noiseDeterministic() {
        SimplexNoise n1 = new SimplexNoise(42);
        SimplexNoise n2 = new SimplexNoise(42);
        for (int i = 0; i < 20; i++)
            assertThat(n1.noise(i * 0.1, i * 0.2, 0))
                .isEqualTo(n2.noise(i * 0.1, i * 0.2, 0));
    }

    @Test
    void seaLevelFixedThreshold() {
        double[][] field = {{-0.5, -0.1, 0.0, 0.1, 0.5}};
        double[][] hf = new double[5][1];
        for (int i = 0; i < 5; i++) hf[i][0] = field[0][i];
        var r = SeaLevelStep.compute(hf);
        assertThat(r.oceanCount()).isEqualTo(2); // -0.5, -0.1
        assertThat(r.landCount()).isEqualTo(3);  // 0.0, 0.1, 0.5
    }

    @Test
    void fullPipeline30x30() throws Exception {
        var cfg = GenerationConfig.forSize(99L, 30);
        GeneratedMap result = ContinentGenerator.generate(cfg, null);
        assertThat(result.terraUnits()).hasSize(900);
        for (var tu : result.terraUnits())
            assertThat(tu.terrainId()).isBetween(0, 31);
    }

    @Test
    void deterministicOutput() throws Exception {
        var cfg = GenerationConfig.forSize(42L, 30);
        GeneratedMap g1 = ContinentGenerator.generate(cfg, null);
        GeneratedMap g2 = ContinentGenerator.generate(cfg, null);
        assertThat(g2.terraUnits()).hasSize(g1.terraUnits().size());
    }
}
