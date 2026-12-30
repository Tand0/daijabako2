package com.github.tand0.daijabako2.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public class XMLDataTest {

    @Test
    public void 同梱データを読める() throws IOException {
        try (InputStream in = Files.newInputStream(Paths.get("src/main/assets", GameConst.DATA_XML))) {
            XMLData data = new XMLData(in);
            assertEquals(5, data.getContryList().size());
            assertEquals("バラノーラ", data.getContryList().get(0).getTitle());
        }
    }

    @Test
    public void 壊れたXMLは例外になる() {
        InputStream in = new ByteArrayInputStream("<root><contry>".getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> new XMLData(in));
    }
}
