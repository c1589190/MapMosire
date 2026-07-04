package com.mapmosire.validate;

import com.mapmosire.model.*;
import com.mapmosire.store.*;
import org.junit.jupiter.api.*;
import java.nio.file.*;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;

class MapValidatorTest {
    private Path terraPath, groupPath, objectPath;
    private TerraUnitStore ts;
    private GroupStore gs;
    private ObjectStore os;
    static final String MID = "test";

    @BeforeEach
    void setUp() throws Exception {
        terraPath = Files.createTempFile("tv-",".db");
        groupPath = Files.createTempFile("gv-",".db");
        objectPath = Files.createTempFile("ov-",".db");
        ts = new TerraUnitStore(terraPath);
        gs = new GroupStore(groupPath);
        os = new ObjectStore(objectPath);
    }

    @AfterEach
    void tearDown() throws Exception {
        ts.close(); gs.close(); os.close();
        Files.deleteIfExists(terraPath); Files.deleteIfExists(groupPath); Files.deleteIfExists(objectPath);
    }

    @Test
    void validPasses() throws Exception {
        ts.fill(MID,0,9,0,7,1,0);
        long gid = gs.createGroup(MID,"T",GroupType.CITY,
                Set.of(new HexCoord(3,2),new HexCoord(4,2)),Map.of());
        os.createObject(MID,gid,new HexCoord(3,2),"U",ObjectType.ARMY,Map.of());
        assertThat(MapValidator.validate(ts,gs,os,MID).valid()).isTrue();
    }

    @Test
    void objectOutsideFails() throws Exception {
        ts.fill(MID,0,9,0,7,1,0);
        long gid = gs.createGroup(MID,"T",GroupType.CITY,
                Set.of(new HexCoord(3,2)),Map.of());
        os.createObject(MID,gid,new HexCoord(5,5),"U",ObjectType.ARMY,Map.of());
        var r = MapValidator.validate(ts,gs,os,MID);
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e->e.contains("outside its group"));
    }

    @Test
    void groupCellNotInTerraFails() throws Exception {
        ts.fill(MID,0,5,0,5,1,0);
        gs.createGroup(MID,"T",GroupType.PROVINCE,
                Set.of(new HexCoord(3,3),new HexCoord(7,7)),Map.of());
        var r = MapValidator.validateGroupCellsExist(ts,gs,MID);
        assertThat(r.valid()).isFalse();
        assertThat(r.errors()).anyMatch(e->e.contains("does not exist"));
    }
}
