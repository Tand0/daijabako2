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

    @Test
    public void 外交の相手も保存され_相手のない古い保存も読める() throws Exception {
        Player player = new Player(null);
        player.play();
        State state = new State(null, load());
        restore(state, player.middle);
        EventContry partner = state.getData().getContryList().get(2);
        EventPerson person = state.getData().getContryList().get(0).getPersonList().get(0);
        person.setToContry(partner);
        byte[] data = save(state);

        State copy = new State(null, load());
        restore(copy, data);
        assertEquals(partner.getTitle(), copy.getData().getContryList().get(0).getPersonList().get(0)
                .getToContry().getTitle());

        // 前の版の保存には、最後にある相手の国の番号(1人4バイト)がない
        int people = state.getData().getContryList().stream().mapToInt(c -> c.getPersonList().size()).sum();
        State old = new State(null, load());
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(
                Arrays.copyOf(data, data.length - people * 4)));
        old.restore(in, false);
        assertEquals(0, in.available());
        assertEquals(state.getTurn(), old.getTurn());
    }

    @Test
    public void 外交は選んだ国に効き_MPは決めた値で増減する() throws Exception {
        Player player = new Player(null);
        player.play();
        for (int target = 1; target <= 4; target++) {
            State state = new State(null, load());
            restore(state, player.middle);
            EventContry mine = state.getData().getContryList().get(0);
            EventContry partner = state.getData().getContryList().get(target);
            for (EventContry contry : state.getData().getContryList()) {
                Arrays.fill(contry.getLike(), 10);
                EventPerson first = contry.getPersonList().get(0);
                first.setHp(50);
            }
            mine.setMoney(1000);
            EventPerson person = mine.getPersonList().get(0);
            person.setMp(50);
            person.setSelection(SelectionData.getSignatureToSelectionData(SelectionData.SG.HN));
            person.setToLocation(null);
            person.setToContry(partner);
            // 戦闘で友好度が変わらないように、ほかの国の人を離す
            EventLocation away = person.getLocation().getLocationSet().iterator().next();
            state.getData().getContryList().stream().filter(c -> c != mine)
                    .flatMap(c -> c.getPersonList().stream())
                    .filter(p -> p.getLocation() == person.getLocation())
                    .forEach(p -> p.setLocation(away));
            state.myPerson = person;
            state.invokePerson();
            for (EventContry contry : state.getData().getContryList()) {
                if (contry == partner) {
                    assertEquals(30, contry.getLike()[mine.getContryNumber()]);
                } else if (contry != mine) {
                    assertTrue(contry.getLike()[mine.getContryNumber()] <= 15);
                }
            }
            assertEquals(50 - 5 + Math.min(person.getStr(), 5), person.getMp());
        }
        int[] mp = Arrays.stream(SelectionData.DATA).mapToInt(data -> data.mp).toArray();
        assertArrayEquals(new int[]{0, -20, -5, 5, -20, -20, -5, -5, -5, 100}, mp);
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
        state.restore(in, true);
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
