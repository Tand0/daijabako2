package com.github.tand0.daijabako2;

import android.content.Context;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventPerson;
import com.github.tand0.daijabako2.util.GameConst;
import com.github.tand0.daijabako2.util.XMLData;

import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

/** アプリに同梱したゲームデータを読み込む */
public final class GameData {

    private GameData() {
    }

    /**
     * assetsのdata.xmlを読み込む。
     * ゲーム中に書き換わるので、新しいゲームを始めるたびに呼び出すこと。
     */
    public static XMLData load(Context context) throws IOException {
        try (InputStream in = context.getAssets().open(GameConst.DATA_XML)) {
            XMLData data = new XMLData(in);
            setCommonFaces(context, data);
            return data;
        }
    }

    /** 専用の顔がない人物に、汎用の顔をランダムに割り当てる */
    private static void setCommonFaces(Context context, XMLData data) throws IOException {
        String[] faces = context.getAssets().list(GameConst.COMMON_FACES);
        if (faces == null || faces.length == 0) {
            throw new IOException("汎用の顔がありません");
        }
        Random random = new Random();
        for (EventContry contry : data.getContryList()) {
            for (EventPerson person : contry.getPersonList()) {
                if (person.getIconName() == null) {
                    person.setIconName(GameConst.COMMON_FACES + "/" + faces[random.nextInt(faces.length)]);
                }
            }
        }
    }
}
