package com.github.tand0.daijabako2.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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
    public void 外交の相手も保存される() throws Exception {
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

    /** 途中まで進めたゲームを、国の人が1人ずつの状態にする */
    private static State prepare(byte[] data) throws Exception {
        State state = new State(null, load());
        restore(state, data);
        for (EventContry contry : state.getData().getContryList()) {
            Arrays.fill(contry.getLike(), 50);
            contry.setMoney(100);
            contry.getPersonList().forEach(person -> person.setHp(-1));
            contry.getPersonList().get(0).setHp(100);
            contry.getLocationSet().clear();
            contry.addLocation(contry.getPersonList().get(0).getLocation());
        }
        state.getData().getSinarioList().forEach(sinario -> sinario.setCount(0));
        return state;
    }

    private static List<String> milestones(State state, EventContry contry) {
        state.myContry = contry;
        state.myPerson = contry.getArivePersonList().get(0);
        List<EventSinario> before = state.getData().getSinarioList().stream()
                .filter(sinario -> sinario.getCount() == 0).collect(Collectors.toList());
        state.findMilestones();
        return before.stream().filter(sinario -> sinario.getCount() == 1)
                .map(sinario -> sinario.getTitle().replace(contry.getTitle() + " ", ""))
                .collect(Collectors.toList());
    }

    @Test
    public void どの国でも節目のイベントが1回ずつ起きる() throws Exception {
        Player player = new Player(null);
        player.play();
        for (int i = 0; i < 5; i++) {
            State state = prepare(player.middle);
            EventContry mine = state.getData().getContryList().get(i);
            EventContry other = state.getData().getContryList().get((i + 1) % 5);
            List<EventLocation> all = new ArrayList<>(state.getData().getLocationSet());
            assertEquals(Collections.emptyList(), milestones(state, mine));

            List<EventPerson> people = mine.getPersonList().stream()
                    .filter(person -> !person.isWanderer()).collect(Collectors.toList());
            assertTrue(mine.getTitle(), 10 <= people.size());
            people.get(1).setHp(50);
            assertEquals(Arrays.asList("はじめての仲間"), milestones(state, mine));
            assertEquals("2回は起きない", Collections.emptyList(), milestones(state, mine));
            people.get(1).setHp(-1);
            assertEquals(Arrays.asList("最後の1人"), milestones(state, mine));
            people.subList(0, 10).forEach(person -> person.setHp(50));
            assertEquals(Arrays.asList("仲間が10人"), milestones(state, mine));

            mine.getLocationSet().addAll(all.subList(0, 2));
            mine.getLocationSet().retainAll(all.subList(0, 2));
            assertEquals(Arrays.asList("地域が2つ"), milestones(state, mine));
            mine.getLocationSet().addAll(all.subList(0, 5));
            assertEquals(Arrays.asList("地域が5つ"), milestones(state, mine));
            mine.getLocationSet().addAll(all.subList(0, 9));
            assertEquals(Collections.emptyList(), milestones(state, mine));
            mine.getLocationSet().addAll(all.subList(0, 10));
            assertEquals(Arrays.asList("地域の半分"), milestones(state, mine));
            mine.getLocationSet().addAll(all);
            assertEquals(Arrays.asList("すべての地域"), milestones(state, mine));
            mine.getLocationSet().clear();
            assertEquals(Arrays.asList("領土がない"), milestones(state, mine));

            mine.setMoney(0);
            assertEquals(Arrays.asList("お金がない"), milestones(state, mine));
            mine.setMoney(1000);
            assertEquals(Arrays.asList("お金持ち"), milestones(state, mine));
            other.getLike()[i] = 0;
            assertEquals(Collections.emptyList(), milestones(state, mine));
            other.getLike()[i] = -1;
            assertEquals(Arrays.asList("きらわれた"), milestones(state, mine));
            other.getLike()[i] = 101;
            assertEquals(Arrays.asList("大の仲良し"), milestones(state, mine));

            other.getPersonList().forEach(person -> person.setHp(-1));
            assertEquals(Arrays.asList("よその国が全滅"), milestones(state, mine));
            state.getData().getContryList().get((i + 2) % 5).getPersonList().forEach(p -> p.setHp(-1));
            state.getData().getContryList().get((i + 3) % 5).getPersonList().forEach(p -> p.setHp(-1));
            assertEquals(Arrays.asList("残り2国"), milestones(state, mine));
        }
    }

    @Test
    public void 仲の悪い国は友好度が低い状態から始まる() throws Exception {
        State state = new State(null, load());
        state.createMap();
        List<EventContry> list = state.getData().getContryList();
        for (EventContry a : list) {
            for (EventContry b : list) {
                boolean rival = a != b && Arrays.asList("グンマー帝国", "イバラニア王国")
                        .containsAll(Arrays.asList(a.getTitle(), b.getTitle()));
                int like = a.getLike()[b.getContryNumber()];
                assertTrue(rival ? 1 <= like && like <= 10 : 20 <= like);
            }
        }
    }

    @Test
    public void MPや治安が足りないときは休憩になる() throws Exception {
        Player player = new Player(null);
        player.play();
        SelectionData add = SelectionData.getSignatureToSelectionData(SelectionData.SG.AD);
        for (EventPerson.Shortage shortage : EventPerson.Shortage.values()) {
            State state = prepare(player.middle);
            EventPerson person = state.getData().getContryList().get(0).getPersonList().get(0);
            person.setHp(10);
            person.setMp(shortage == EventPerson.Shortage.MP ? 1 : 50);
            person.getLocation().setTecnic(person.getNeedTecnic()
                    - (shortage == EventPerson.Shortage.TECNIC ? 1 : 0));
            person.setSelection(add);
            person.setToLocation(null);
            // 戦闘が起きないように、ほかの国の人を離す
            state.getData().getContryList().stream().flatMap(c -> c.getArivePersonList().stream())
                    .filter(p -> p != person && p.getLocation() == person.getLocation())
                    .forEach(p -> p.setLocation(person.getLocation().getLocationSet().iterator().next()));
            assertEquals(shortage, person.getShortage(add));
            state.myPerson = person;
            state.invokePerson();
            boolean done = shortage == EventPerson.Shortage.NONE;
            assertEquals(done ? SelectionData.SG.AD : SelectionData.SG.SL, person.getSelection().signature);
            assertEquals(done ? 2 : 1, person.getContry().getArivePersonList().size());
            assertEquals(done ? 10 : 70, person.getHp());
        }
    }

    @Test
    public void じゃば娘はどの国の仲間にもなり_所属も保存される() throws Exception {
        Player player = new Player(null);
        player.play();
        for (int i = 0; i < 5; i++) {
            State state = prepare(player.middle);
            int id = state.getDataId();
            EventContry mine = state.getData().getContryList().get(i);
            EventPerson leader = mine.getPersonList().get(0);
            // ほかに仲間にできる人がいない状態で「ふえる」を実行する
            mine.getPersonList().stream().filter(p -> !p.isWanderer()).forEach(p -> p.setHp(100));
            mine.setMoney(1000);
            leader.setMp(100);
            leader.setSelection(SelectionData.getSignatureToSelectionData(SelectionData.SG.AD));
            leader.setToLocation(null);
            leader.getLocation().setTecnic(100);
            for (EventContry contry : state.getData().getContryList()) {
                if (contry != mine) {
                    contry.getPersonList().forEach(p -> p.setHp(-1));
                }
            }
            state.getData().getContryList().get((i + 1) % 5).getPersonList().get(0).setHp(100);
            state.getData().getContryList().get((i + 1) % 5).getPersonList().get(0)
                    .setLocation(leader.getLocation().getLocationSet().iterator().next());
            state.myPerson = leader;
            state.invokePerson();
            EventPerson girl = mine.getArivePersonList().stream()
                    .filter(EventPerson::isWanderer).findFirst().orElseThrow(AssertionError::new);
            assertEquals("じゃば娘", girl.getTitle());
            assertEquals(mine, girl.getContry());
            assertTrue(state.getTurn() + 3 <= girl.getEventTurn());

            byte[] data = save(state);
            State copy = new State(null, load());
            restore(copy, data);
            assertArrayEquals(data, save(copy));
            assertEquals(id, state.getDataId());
            assertTrue(copy.getData().getContryList().get(i).getArivePersonList().stream()
                    .anyMatch(EventPerson::isWanderer));

            List<String> joined = milestones(state, mine);
            assertTrue(joined.toString(), joined.contains("じゃば娘が仲間に"));
            assertFalse(joined.contains("じゃば娘との日々"));
            girl.setEventTurn(state.getTurn());
            assertEquals(Arrays.asList("じゃば娘との日々"), milestones(state, mine));
            girl.setHp(0);
            assertEquals(Arrays.asList("じゃば娘とのお別れ"), milestones(state, mine));
        }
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
