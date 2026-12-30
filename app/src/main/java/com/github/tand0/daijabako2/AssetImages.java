package com.github.tand0.daijabako2;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import android.util.LruCache;

import java.io.IOException;
import java.io.InputStream;

/** assetsの画像を読み込み、最近使ったものを覚えておく */
final class AssetImages {

    private static final int CACHE_BYTES = 32 * 1024 * 1024;

    private final AssetManager assets;
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap image) {
            return image.getByteCount();
        }
    };

    AssetImages(Context context) {
        assets = context.getAssets();
    }

    /**
     * 画像を読み込む。
     * @param shrink 縦横を何分の1にするか(2の累乗)
     * @return 画像(nameがnullのときや、読み込めないときはnull)
     */
    Bitmap load(String name, int shrink) {
        if (name == null) {
            return null;
        }
        String key = shrink + ":" + name;
        Bitmap image = cache.get(key);
        if (image == null) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = shrink;
            try (InputStream in = assets.open(name)) {
                image = BitmapFactory.decodeStream(in, null, options);
            } catch (IOException e) {
                Log.w("AssetImages", "画像を読み込めません: " + name, e);
            }
            if (image != null) {
                cache.put(key, image);
            }
        }
        return image;
    }
}
