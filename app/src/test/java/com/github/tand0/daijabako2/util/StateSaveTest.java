package com.github.tand0.daijabako2.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** 途中経過の保存と読み込みのテスト */
public class StateSaveTest {

    private static final int LAST_TURN = 8;

    @Test
    public void どの場面で保存しても_同じ状態に戻る() throws Exception {
        Player player = new Player(null);
        player.play();
        assertTrue("保存した場面: " + player.phases, 5 <= player.phases.size());
        assertTrue(player.phases.contains(State.NOW.SELECT_CONT_WAIT));
        assertTrue(player.phases.contains(State.NOW.MOVE_PERSON_POST));

        // 途中から始めても、最後まで進む
        Player next = new Player(player.middle);
        next.play();
        assertTrue(player.middleTurn < next.state.getTurn() || next.state.getNow() == State.NOW.END);
    }

    @Test
    public void 壊れた途中経過はエラーになる() throws Exception {
        Player player = new Player(null);
        player.play();
        byte[] half = Arrays.copyOf(player.middle, player.middle.length / 2);
        assertThrows(IOException.class, () -> restore(new State(null, load()), half));
        byte[] broken = player.middle.clone();
        Arrays.fill(broken, 12, 16, (byte) 0x7f);
        assertThrows(IOException.class, () -> restore(new State(null, load()), broken));
    }

    private static XMLData load() throws IOException {
        try (InputStream in = Files.newInputStream(Paths.get("src/main/assets/" + GameConst.DATA_XML))) {
            return new XMLData(in);
        }
    }

    private static byte[] save(State state) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        state.save(new DataOutputStream(out));
        return out.toByteArray();
    }

    private static void restore(State state, byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        state.restore(in);
        assertEquals("読み残しがある", 0, in.available());
    }

    /** 決まったターンまでゲームを進め、画面が更新されるたびに保存と復元を比べる */
    private static final class Player implements GameView {
        final State state;
        final Set<State.NOW> phases = new HashSet<>();
        byte[] middle;
        int middleTurn;
        private int firstTurn;
        private int shown;
        private Throwable error;
        private volatile boolean finished;

        Player(byte[] data) throws IOException {
            state = new State(this, load());
            if (data != null) {
                restore(state, data);
                firstTurn = state.getTurn();
            }
        }

        void play() throws Exception {
            Thread thread = new Thread(state::run);
            thread.start();
            long limit = System.currentTimeMillis() + 60000;
            while (!finished && System.currentTimeMillis() < limit) {
                state.action(State.ACTION_TYPE.IGNRE);
                Thread.sleep(1);
            }
            thread.interrupt();
            thread.join(5000);
            if (error != null) {
                throw new AssertionError(error);
            }
            assertTrue("時間内に進まない", finished);
        }

        @Override
        public void showBase(boolean bigEvent, boolean showTable, boolean showSelect) {
            if (finished) {
                return;
            }
            try {
                if (state.canSave() && shown++ % 7 == 0) {
                    byte[] data = save(state);
                    State copy = new State(null, load());
                    assertEquals(state.getDataId(), copy.getDataId());
                    restore(copy, data);
                    assertArrayEquals(data, save(copy));
                    phases.add(state.getNow());
                    middle = data;
                    middleTurn = state.getTurn();
                }
                if (state.getNow() == State.NOW.SELECT_CONT_WAIT) {
                    state.action(State.ACTION_TYPE.TURN_END);
                }
                finished = state.getNow() == State.NOW.END || firstTurn + LAST_TURN <= state.getTurn();
            } catch (Throwable e) {
                error = e;
                finished = true;
            }
        }

        @Override
        public void createFrame(State state) {
        }

        @Override
        public void addMessage(Message.TYPE type, String title, String message,
                               String miniEvent, String bigEvent) {
        }

        @Override
        public void updateTableValue() {
        }

        @Override
        public void changeMap() {
        }

        @Override
        public void showMap() {
        }
    }
}
