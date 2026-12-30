package com.github.tand0.daijabako2;

import android.content.Context;

import com.github.tand0.daijabako2.util.GameConst;
import com.github.tand0.daijabako2.util.XMLData;

import java.io.IOException;
import java.io.InputStream;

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
            return new XMLData(in);
        }
    }
}
