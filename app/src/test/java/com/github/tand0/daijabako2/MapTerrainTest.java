package com.github.tand0.daijabako2;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.GameConst;
import com.github.tand0.daijabako2.util.State;
import com.github.tand0.daijabako2.util.XMLData;

import org.junit.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** 地域の選び方と、地形のテスト */
public class MapTerrainTest {

    /** createMapを呼べるようにする */
    private static final class MapState extends State {
        MapState(XMLData data) {
            super(null, data);
        }

        @Override
        protected void createMap() {
            super.createMap();
        }
    }

    private static List<EventLocation> createLocations() throws Exception {
        try (InputStream in = Files.newInputStream(Paths.get("src/main/assets", GameConst.DATA_XML))) {
            MapState state = new MapState(new XMLData(in));
            state.createMap();
            return new ArrayList<>(state.getData().getLocationSet());
        }
    }

    @Test
    public void 地域はゲームごとに選ばれ_離れて置かれ_必ず陸になる() throws Exception {
        Set<Set<String>> names = new HashSet<>();
        for (int seed = 0; seed < 20; seed++) {
            List<EventLocation> locations = createLocations();
            assertEquals(GameConst.LOCATION_COUNT, locations.size());
            Set<String> titles = new HashSet<>();
            for (EventLocation location : locations) {
                titles.add(location.getTitle());
                assertTrue(locations.containsAll(location.getLocationSet()));
                for (EventLocation other : locations) {
                    assertTrue(location == other || 15 <= location.getRange(other));
                }
            }
            names.add(titles);

            MapTerrain terrain = new MapTerrain(new Random(seed));
            for (int i = 0; i < 51; i++) {
                terrain.change(locations);
            }
            int[] pixels = terrain.getPixels();
            for (EventLocation location : locations) {
                assertFalse(MapTerrain.isSea(pixels[location.getY() * MapTerrain.WIDTH + location.getX()]));
            }
            int sea = 0;
            for (int pixel : pixels) {
                sea += MapTerrain.isSea(pixel) ? 1 : 0;
            }
            double rate = (double) sea / pixels.length;
            assertTrue("海の割合 " + rate, 0.2 < rate && rate < 0.5);
        }
        assertNotEquals(1, names.size());
    }
}
