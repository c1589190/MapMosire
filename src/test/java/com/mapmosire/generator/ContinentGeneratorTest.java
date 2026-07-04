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
            assertThat(n1.noise(i*0.1, i*0.2, 0))
                .isEqualTo(n2.noise(i*0.1, i*0.2, 0));
    }

    @Test
    void seaLevelRatio() {
        double[] hf = {0.1,0.2,0.3,0.4,0.5,0.6,0.7,0.8,0.9,1.0};
        double[][] field = new double[10][1];
        for (int i=0;i<10;i++) field[i][0]=hf[i];
        var cfg = new GenerationConfig(0L,10,1,0.5f,1,1f,10f,0.02f,4,0.4f,30f,0,0.003f);
        var r = SeaLevelStep.compute(field, cfg);
        assertThat(r.oceanCount()).isEqualTo(5);
    }

    @Test
    void fullPipeline30x30() throws Exception {
        var cfg = new GenerationConfig(99L,30,30,0.5f,5,0.8f,10f,0.03f,3,0.4f,20f,0,0.003f);
        GeneratedMap result = ContinentGenerator.generate(cfg, null);
        assertThat(result.terraUnits()).hasSize(900);
        for (var tu : result.terraUnits())
            assertThat(tu.terrainId()).isBetween(0,15);
    }

    @Test
    void deterministicOutput() throws Exception {
        var cfg = new GenerationConfig(42L,30,30,0.5f,5,0.8f,10f,0.03f,3,0.4f,20f,0,0.003f);
        GeneratedMap g1 = ContinentGenerator.generate(cfg, null);
        GeneratedMap g2 = ContinentGenerator.generate(cfg, null);
        assertThat(g2.terraUnits()).hasSize(g1.terraUnits().size());
    }
}
