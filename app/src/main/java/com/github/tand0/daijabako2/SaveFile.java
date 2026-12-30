package com.github.tand0.daijabako2;

import android.content.Context;
import android.util.AtomicFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** 途中経過のファイル。端末の中だけに置き、バックアップの対象にもしない */
final class SaveFile {

    static final String NAME = "game.sav";

    /** 書き込む内容 */
    interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    /** 前のゲームの保存と、次のゲームの読み込みが重ならないようにする */
    private static final Object LOCK = new Object();

    private final AtomicFile file;

    SaveFile(Context context) {
        file = new AtomicFile(new File(context.getNoBackupFilesDir(), NAME));
    }

    boolean exists() {
        synchronized (LOCK) {
            return file.getBaseFile().exists();
        }
    }

    /** 保存する。失敗したときは、前の保存がそのまま残る */
    void save(Writer writer) throws IOException {
        // 途中で失敗してもファイルに触らないよう、先に全部作る。
        // 圧縮は細かく分けると遅いので、最後にまとめて1回で行う
        ByteArrayOutputStream plain = new ByteArrayOutputStream(1 << 18);
        writer.write(new DataOutputStream(plain));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            plain.writeTo(out);
        }
        synchronized (LOCK) {
            FileOutputStream out = file.startWrite();
            try {
                out.write(bytes.toByteArray());
                file.finishWrite(out);
            } catch (IOException e) {
                file.failWrite(out);
                throw e;
            }
        }
    }

    /** 読み込む。最後まで読んで、壊れていないことを確かめてから返す */
    DataInputStream load() throws IOException {
        byte[] packed;
        synchronized (LOCK) {
            packed = file.readFully();
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            byte[] buffer = new byte[8192];
            for (int size = in.read(buffer); 0 <= size; size = in.read(buffer)) {
                bytes.write(buffer, 0, size);
            }
        }
        return new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    }

    void delete() {
        synchronized (LOCK) {
            file.delete();
        }
    }
}
