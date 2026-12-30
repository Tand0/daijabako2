package com.github.tand0.daijabako2;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventPerson;
import com.github.tand0.daijabako2.util.XMLData;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.w3c.dom.Document;

import java.io.IOException;
import java.io.InputStream;

import javax.xml.parsers.DocumentBuilderFactory;

/** AndroidのXMLパーサーで、同梱データが欠けずに読めることを確かめる */
@RunWith(AndroidJUnit4.class)
public class GameDataTest {

    private final Context context =
            InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test
    public void 全要素を読める() throws Exception {
        Document xml;
        try (InputStream in = context.getAssets().open("xml/data.xml")) {
            xml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
        }
        XMLData data = GameData.load(context);
        assertEquals(5, data.getContryList().size());
        assertEquals(count(xml, "contry"), data.getContryList().size());
        assertEquals(count(xml, "sinario"), data.getSinarioList().size());
        assertEquals(count(xml, "location"), data.getLocationSet().size());
        assertEquals(count(xml, "person"),
                data.getContryList().stream().mapToInt(c -> c.getPersonList().size()).sum());
        assertFalse(data.getSinarioList().get(0).getMessage().isEmpty());
    }

    @Test
    public void 人物の設定と画像がそろっている() throws IOException {
        XMLData data = GameData.load(context);
        EventPerson jabako = null;
        for (EventContry contry : data.getContryList()) {
            for (EventPerson person : contry.getPersonList()) {
                if (person.getIconName() != null) {
                    context.getAssets().open(person.getIconName()).close();
                }
                if ("じゃば娘".equals(person.getTitle())) {
                    jabako = person;
                }
            }
        }
        assertEquals(20, jabako.getStr());
        assertEquals("じゃば", jabako.getGobi());
    }

    private static int count(Document xml, String tag) {
        return xml.getElementsByTagName(tag).getLength();
    }
}
