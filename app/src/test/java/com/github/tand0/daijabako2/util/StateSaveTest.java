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
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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
            contry.setAlly(null);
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
            // 森で休憩すると、余分に回復する
            int rest = person.getLocation().getKind() == EventLocation.KIND.FOREST
                    ? Math.min(100, 70 + State.FOREST_HP) : 70;
            assertEquals(done ? 10 : rest, person.getHp());
        }
    }

    /** 1国目の1人と、となりにいる2国目の1人だけが向き合う状態にする */
    private static State faceOff(byte[] data) throws Exception {
        State state = prepare(data);
        List<EventContry> list = state.getData().getContryList();
        list.forEach(contry -> contry.getLocationSet().clear());
        EventPerson me = list.get(0).getPersonList().get(0);
        EventLocation next = me.getLocation().getLocationSet().iterator().next();
        for (int i = 1; i < 5; i++) {
            EventPerson person = list.get(i).getPersonList().get(0);
            person.setLocation(state.getData().getLocationSet().stream()
                    .filter(l -> l != next && l != me.getLocation()).findFirst().get());
        }
        list.get(1).getPersonList().get(0).setLocation(next);
        list.get(0).addLocation(me.getLocation());
        list.get(1).addLocation(next);
        me.setMp(100);
        me.setSelection(SelectionData.getSignatureToSelectionData(SelectionData.SG.FT));
        me.setToLocation(next);
        me.setToContry(null);
        state.myPerson = me;
        return state;
    }

    @Test
    public void 戦闘の予想は_実際のダメージと合う() throws Exception {
        Player player = new Player(null);
        player.play();
        for (int i = 0; i < 200; i++) {
            State state = faceOff(player.middle);
            EventPerson foe = state.getData().getContryList().get(1).getPersonList().get(0);
            Forecast forecast = state.getForecast(state.myPerson);
            assertEquals(foe.getTitle(), forecast.foeName);
            foe.setHp(100);
            state.invokePerson();
            int damage = 100 - foe.getHp();
            assertTrue(damage + " " + forecast.damageMin + "-" + forecast.damageMax,
                    forecast.damageMin <= damage && damage <= forecast.damageMax);
        }
    }

    @Test
    public void 同盟国は攻めず_選んで攻めると裏切りになる() throws Exception {
        Player player = new Player(null);
        player.play();
        State state = faceOff(player.middle);
        List<EventContry> list = state.getData().getContryList();
        EventContry mine = list.get(0);
        EventContry ally = list.get(1);
        mine.setAlly(ally);
        ally.setAlly(mine);
        state.setLevel(State.LEVEL.HARD);

        // 難しさと同盟国は保存される。前の版の保存では、初めの値になる
        byte[] data = save(state);
        State copy = new State(null, load());
        restore(copy, data);
        assertEquals(ally.getTitle(), copy.getData().getContryList().get(0).getAlly().getTitle());
        int extra = 2 + state.getLevel().name().length() + (4 + 1) * 5;
        State old = new State(null, load());
        old.restore(new DataInputStream(new ByteArrayInputStream(data, 0, data.length - extra)), false);
        assertEquals(State.LEVEL.NORMAL, old.getLevel());
        assertEquals(null, old.getData().getContryList().get(0).getAlly());

        assertTrue(state.getFoes(mine, state.myPerson.getToLocation()).isEmpty());
        assertEquals(ally.getTitle(), state.getForecast(state.myPerson).betrayed);
        state.invokePerson();
        assertEquals(null, mine.getAlly());
        assertEquals(null, ally.getAlly());
        assertTrue(ally.getLike()[0] < 0);
        assertTrue(list.get(2).getLike()[0] <= 20);
    }

    @Test
    public void 友好度が高いと同盟を結ぶ() throws Exception {
        Player player = new Player(null);
        player.play();
        State state = faceOff(player.middle);
        List<EventContry> list = state.getData().getContryList();
        // 領土のある国が3つ以上あるときだけ結べる
        list.get(2).addLocation(list.get(2).getPersonList().get(0).getLocation());
        state.myPerson.setSelection(SelectionData.getSignatureToSelectionData(SelectionData.SG.HN));
        state.myPerson.setToLocation(null);
        state.myPerson.setToContry(list.get(1));
        state.invokePerson();
        assertEquals(null, list.get(0).getAlly());
        list.get(1).getLike()[0] = 101;
        list.get(0).getLike()[1] = 101;
        state.myPerson.setMp(100);
        state.invokePerson();
        assertEquals(list.get(1), list.get(0).getAlly());
        assertEquals(list.get(0), list.get(1).getAlly());
    }

    @Test
    public void 最後の1か所に追い込まれた国からは_ターンごとに1人去る() throws Exception {
        Player player = new Player(null);
        player.play();
        State state = prepare(player.middle);
        EventContry mine = state.getData().getContryList().get(0);
        state.getData().getContryList().forEach(contry -> contry.expanded = false);
        mine.getPersonList().subList(0, 3).forEach(person -> person.setHp(100));
        EventLocation home = mine.getLocationSet().iterator().next();

        state.turn = State.LEAVE_TURN;
        // 始めから1か所の国は減らない
        state.leaveCornered();
        assertEquals(3, mine.getArivePersonList().size());

        // 2か所になってから1か所に減ると、最後の1人になるまで1人ずつ去る
        mine.getLocationSet().addAll(state.getData().getLocationSet());
        state.leaveCornered();
        assertEquals(3, mine.getArivePersonList().size());
        mine.getLocationSet().retainAll(Collections.singleton(home));
        State copy = new State(null, load());
        restore(copy, save(state));
        assertTrue(copy.getData().getContryList().get(0).expanded);
        // 10ターン目になるまでは去らない
        state.turn = State.LEAVE_TURN - 1;
        state.leaveCornered();
        assertEquals(3, mine.getArivePersonList().size());
        state.turn = State.LEAVE_TURN;
        for (int left : new int[]{2, 1, 1}) {
            state.leaveCornered();
            assertEquals(left, mine.getArivePersonList().size());
        }

        // 空き地がなくなっても、1か所の国は減る
        mine.expanded = false;
        mine.getPersonList().subList(0, 3).forEach(person -> person.setHp(100));
        EventContry other = state.getData().getContryList().get(1);
        state.getData().getContryList().stream().filter(c -> c != mine)
                .forEach(c -> c.getLocationSet().clear());
        other.getLocationSet().addAll(state.getData().getLocationSet());
        other.getLocationSet().remove(home);
        state.leaveCornered();
        assertEquals(2, mine.getArivePersonList().size());
    }

    @Test
    public void お金と治安の予想は_実際の増減と合う() throws Exception {
        Player player = new Player(null);
        player.play();
        for (SelectionData data : SelectionData.DATA) {
            for (int like : new int[]{50, -50}) {
                if (data.move != 0) {
                    continue; // 移動や仲間を増やす行動は、場所や人によって変わる
                }
                State state = faceOff(player.middle);
                EventContry mine = state.getData().getContryList().get(0);
                state.getData().getContryList().forEach(contry -> Arrays.fill(contry.getLike(), like));
                state.myPerson.setSelection(data);
                state.myPerson.setToLocation(null);
                state.myPerson.getLocation().setTecnic(50);
                state.myPerson.setToContry(data.isDiplomacy() ? state.getData().getContryList().get(1) : null);
                Forecast forecast = state.getForecast(state.myPerson);
                assertEquals(forecast.getMoneyMin(data), forecast.getMoneyMax(data));
                state.invokePerson();
                assertEquals(data.title, 100 + forecast.getMoneyMin(data), mine.getMoney());
                assertEquals(data.title, 50 + forecast.getTecnicMin(data),
                        state.myPerson.getLocation().getTecnic());
            }
        }
        SelectionData[] all = SelectionData.DATA;
        assertArrayEquals(new int[]{0, 40, 0, 0, 10, -1, 20, 15, -1, -1},
                Arrays.stream(all).mapToInt(data -> data.tecA).toArray());
        assertArrayEquals(new int[]{0, 40, 0, 0, 12, -1, -1, 5, -1, -1},
                Arrays.stream(all).mapToInt(data -> data.tecB).toArray());
        assertArrayEquals(new int[]{-20, -10, -40, -5, -10, 15, 30, -10, -1, 0},
                Arrays.stream(all).mapToInt(data -> data.moneyA).toArray());
        assertArrayEquals(new int[]{-20, -10, -40, -5, -10, 20, -1, -10, -1, 0},
                Arrays.stream(all).mapToInt(data -> data.moneyB).toArray());
    }

    @Test
    public void 自動のままでも決着の画面まで進む() throws Exception {
        Player player = new Player(null);
        player.play();
        CountDownLatch end = new CountDownLatch(1);
        State[] state = new State[1];
        GameView view = (GameView) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{GameView.class}, (proxy, method, args) -> {
                    if (method.getName().equals("showBase") && state[0].getNow() == State.NOW.END) {
                        end.countDown();
                    }
                    return null;
                });
        state[0] = new State(view, load());
        restore(state[0], player.middle);
        // 1国目が天下を統一した状態にする
        List<EventContry> list = state[0].getData().getContryList();
        list.forEach(contry -> contry.getLocationSet().clear());
        state[0].getData().getLocationSet().forEach(list.get(0)::addLocation);
        for (int i = 0; i < 3; i++) {
            state[0].action(State.ACTION_TYPE.SPEED_UP);
        }
        state[0].action(State.ACTION_TYPE.EXTRNAL_TURNEND);
        Thread thread = new Thread(state[0]::run);
        thread.start();
        // 自分の番で止まったら、ターンを終えて自動に戻す
        boolean done = false;
        for (int i = 0; i < 60 && !done; i++) {
            done = end.await(500, TimeUnit.MILLISECONDS);
            if (state[0].getNow() == State.NOW.SELECT_CONT_WAIT) {
                state[0].action(State.ACTION_TYPE.EXTRNAL_TURNEND);
            }
        }
        thread.interrupt();
        assertTrue("決着の画面が出ない: " + state[0].getNow(), done);
    }

    @Test
    public void おにの先読みは_行動だけを変え_ほかの状態は変えない() throws Exception {
        Player player = new Player(null);
        player.play();
        State state = new State(null, load());
        restore(state, player.middle);
        state.setLookahead(new Lookahead(StateSaveTest::load, 2, 300));
        EventContry contry = state.getData().getContryList().stream()
                .filter(c -> !c.isPc() && c.isAlive()).findFirst().orElseThrow(AssertionError::new);
        // 行動をそろえて保存を比べれば、行動以外が変わっていないことが分かる
        state.getBrain().decide(contry, State.LEVEL.ONI);
        List<int[]> before = contry.getArivePersonList().stream()
                .map(state::readOrder).collect(Collectors.toList());
        byte[] data = save(state);
        new Lookahead(StateSaveTest::load, 2, 300).improve(state, contry);
        for (EventPerson person : contry.getArivePersonList()) {
            assertTrue(person.getSelection() != null);
            assertEquals(EventPerson.Shortage.NONE, person.getShortage(person.getSelection()));
            assertTrue(person.getToLocation() == null
                    || person.getLocation().getLocationSet().contains(person.getToLocation()));
        }
        before.forEach(state::writeOrder);
        assertArrayEquals(data, save(state));
    }

    @Test
    public void 防衛と逃げるでは_敵がいる地域へ移動できず_防衛は自国の中だけ() throws Exception {
        Player player = new Player(null);
        player.play();
        for (SelectionData.SG sg : new SelectionData.SG[]{
                SelectionData.SG.HK, SelectionData.SG.RA, SelectionData.SG.FT}) {
            boolean avoids = sg != SelectionData.SG.FT;
            for (boolean allied : new boolean[]{false, true}) {
                State state = faceOff(player.middle);
                XMLData data = state.getData();
                EventPerson me = state.myPerson;
                EventContry other = data.getContryList().get(1);
                EventLocation here = me.getLocation();
                EventLocation next = other.getPersonList().get(0).getLocation();
                if (allied) {
                    me.getContry().setAlly(other);
                    other.setAlly(me.getContry());
                }
                boolean blocked = avoids && (!allied || sg == SelectionData.SG.HK);
                me.setSelection(SelectionData.getSignatureToSelectionData(sg));
                assertEquals(sg + " " + allied, !blocked, data.canEnter(me, me.getSelection(), next));
                // 自動で選ばれる移動先も、敵を避ける。周りを自国にして、防衛でも動けるようにする
                here.getLocationSet().stream().filter(l -> l != next).forEach(me.getContry()::addLocation);
                if (blocked) {
                    if (sg == SelectionData.SG.HK) {
                        // 国境では動かない
                        data.invokeMovePersion(me);
                        assertEquals(null, me.getToLocation());
                        // 自国の地域なら、敵がいないときだけ入れる
                        other.getLocationSet().clear();
                        me.getContry().addLocation(next);
                        assertEquals(allied, data.canEnter(me, me.getSelection(), next));
                        blocked = !allied;
                    }
                    for (int i = 0; blocked && i < 50; i++) {
                        data.invokeMovePersion(me);
                        assertTrue(me.getToLocation() != next);
                    }
                }
                // 決めたあとに敵が入ってきたときは、その場に残る
                me.setToLocation(next);
                state.invokePerson();
                assertEquals(sg + " " + allied, blocked ? here : next, me.getLocation());
            }
        }
    }

    @Test
    public void 治安不足で休憩すると治安が上がる() throws Exception {
        Player player = new Player(null);
        player.play();
        State state = faceOff(player.middle);
        SelectionData add = SelectionData.getSignatureToSelectionData(SelectionData.SG.AD);
        state.myPerson.setSelection(add);
        state.myPerson.setToLocation(null);
        state.myPerson.getLocation().setTecnic(5);
        assertEquals(10, state.getForecast(state.myPerson).getTecnicMin(add));
        state.invokePerson();
        assertEquals(15, state.myPerson.getLocation().getTecnic());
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
                if (state.canSave() && (shown++ % 7 == 0 || !phases.contains(state.getNow()))) {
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
