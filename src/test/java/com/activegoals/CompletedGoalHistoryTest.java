package com.activegoals;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.client.config.ConfigManager;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CompletedGoalHistoryTest
{
    @Test
    void roundTripSortsNewestFirstAndPreservesUnknownDates()
    {
        CompletedGoalHistory history = new CompletedGoalHistory();
        history.add(new CompletedGoalHistory.Entry("unknown", Skill.MINING, 0, 100, 2, null, null));
        history.add(new CompletedGoalHistory.Entry("older", Skill.FISHING, 10, 200, 0, 11L, 20L));
        history.add(new CompletedGoalHistory.Entry("newer", Skill.MINING, 0, 300, 5, 12L, 30L));
        CompletedGoalHistory decoded = CompletedGoalHistory.decode(history.encode());
        List<CompletedGoalHistory.Entry> entries = decoded.entries();
        assertEquals("newer", entries.get(0).id);
        assertEquals("older", entries.get(1).id);
        assertEquals("unknown", entries.get(2).id);
        assertNull(entries.get(2).completedAtEpochMillis);
        assertEquals(11L, entries.get(1).createdAtEpochMillis);
        assertEquals(history.encode(), decoded.encode());
    }

    @Test
    void rejectsUnknownCorruptAndDuplicateRecords()
    {
        assertThrows(IllegalArgumentException.class, () -> CompletedGoalHistory.decode("v2;future"));
        assertThrows(IllegalArgumentException.class, () -> CompletedGoalHistory.decode("v1;broken"));
        assertThrows(IllegalArgumentException.class, () -> CompletedGoalHistory.decode(
            "v1;a,MINING,0,100,0,,;a,MINING,0,100,0,,"));
    }

    @Test
    void completionIsSavedImmediatelyAndSurvivesRestartAndProfileSwitch() throws Exception
    {
        Fixture f = new Fixture();
        f.profile("a").put("individualGoals", "first,MINING,0,1200,0,false");
        f.start();
        f.complete();
        assertTrue(CompletedGoalHistory.decode(f.profile("a").get(CompletedGoalHistory.KEY)).contains("first"));
        assertTrue(f.plugin.completedGoals().isEmpty(), "Grace-period goal must remain on Active only");

        Fixture restarted = new Fixture(f.profiles);
        restarted.start();
        assertTrue(restarted.plugin.individualGoals().isEmpty());
        assertEquals("first", restarted.plugin.completedGoals().get(0).id);
        assertNotNull(restarted.plugin.completedGoals().get(0).completedAtEpochMillis);

        restarted.profileKey = "b";
        restarted.reload();
        assertTrue(restarted.plugin.completedGoals().isEmpty());
        restarted.profileKey = "a";
        restarted.reload();
        assertEquals("first", restarted.plugin.completedGoals().get(0).id);
        restarted.plugin.removeCompletedGoal("first");
        assertTrue(restarted.plugin.completedGoals().isEmpty());
    }

    @Test
    void failedOrMalformedHistoryKeepsCompletedGoalAndRetries() throws Exception
    {
        Fixture f = new Fixture();
        f.profile("a").put("individualGoals", "first,MINING,0,1200,0,false");
        f.start();
        f.rejectHistoryWrites = true;
        f.complete();
        assertTrue(f.plugin.historySaveError());
        GoalTracker.Goal goal = f.plugin.individualGoals().get(0);
        goal.completedAtNanos = System.nanoTime() - 61_000_000_000L;
        f.plugin.onGameTick(new GameTick());
        assertEquals(1, f.plugin.individualGoals().size());
        f.rejectHistoryWrites = false;
        f.plugin.onGameTick(new GameTick());
        assertFalse(f.plugin.historySaveError());
        assertTrue(f.plugin.individualGoals().isEmpty());
        assertEquals("first", f.plugin.completedGoals().get(0).id);

        f.profile("a").put(CompletedGoalHistory.KEY, "future-version");
        assertTrue(f.plugin.completedGoals().isEmpty());
        assertTrue(f.plugin.historySaveError());
        assertThrows(IllegalStateException.class, () -> f.plugin.removeCompletedGoal("first"));
        assertEquals("future-version", f.profile("a").get(CompletedGoalHistory.KEY));
    }

    @Test
    void deletingDuringGraceRemovesHistoryAndActiveGoal() throws Exception
    {
        Fixture f = new Fixture();
        f.profile("a").put("individualGoals", "first,MINING,0,1200,0,false");
        f.start();
        f.complete();
        f.plugin.removeIndividualGoal("first");
        assertTrue(f.plugin.individualGoals().isEmpty());
        assertFalse(CompletedGoalHistory.decode(f.profile("a").get(CompletedGoalHistory.KEY)).contains("first"));
    }

    @Test
    void failedActiveRemovalPreservesHistoryAndRestoresGoal() throws Exception
    {
        Fixture f = new Fixture();
        f.profile("a").put("individualGoals", "first,MINING,0,1200,0,false");
        f.start();
        f.complete();
        f.rejectActiveWrites = true;
        assertThrows(IllegalStateException.class, () -> f.plugin.removeIndividualGoal("first"));
        assertEquals("first", f.plugin.individualGoals().get(0).id);
        assertTrue(CompletedGoalHistory.decode(f.profile("a").get(CompletedGoalHistory.KEY)).contains("first"));
        Fixture restarted = new Fixture(f.profiles);
        restarted.start();
        assertEquals("first", restarted.plugin.completedGoals().get(0).id);
    }

    private static final class Fixture
    {
        final Map<String, Map<String, String>> profiles;
        final ActiveGoalsPlugin plugin = new ActiveGoalsPlugin();
        final Client client = mock(Client.class);
        final ConfigManager config = mock(ConfigManager.class);
        String profileKey = "a";
        boolean rejectHistoryWrites;
        boolean rejectActiveWrites;

        Fixture() throws Exception { this(new HashMap<>()); }
        Fixture(Map<String, Map<String, String>> profiles) throws Exception
        {
            this.profiles = profiles;
            when(config.getRSProfileKey()).thenAnswer(call -> profileKey);
            when(config.getRSProfileConfiguration(eq(ActiveGoalsPlugin.CONFIG_GROUP), anyString()))
                .thenAnswer(call -> profile(profileKey).get(call.getArgument(1)));
            doAnswer(call -> {
                String key = call.getArgument(1);
                if (rejectHistoryWrites && CompletedGoalHistory.KEY.equals(key)) throw new IllegalStateException("failed");
                if (rejectActiveWrites && "individualGoals".equals(key)) throw new IllegalStateException("failed");
                profile(profileKey).put(key, call.getArgument(2));
                return null;
            }).when(config).setRSProfileConfiguration(eq(ActiveGoalsPlugin.CONFIG_GROUP), anyString(), anyString());
            when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
            when(client.getSkillExperience(Skill.MINING)).thenReturn(1000);
            inject("client", client);
            inject("configManager", config);
            inject("activeGoalsPanel", mock(ActiveGoalsPanel.class));
            inject("clientThread", mock(net.runelite.client.callback.ClientThread.class));
        }
        Map<String, String> profile(String key) { return profiles.computeIfAbsent(key, ignored -> new HashMap<>()); }
        void inject(String field, Object value) throws Exception
        {
            Field f = ActiveGoalsPlugin.class.getDeclaredField(field);
            f.setAccessible(true);
            f.set(plugin, value);
        }
        void start() throws Exception { inject("xpBaselineTicks", 1); plugin.onGameTick(new GameTick()); }
        void reload() throws Exception { inject("individualGoalsLoaded", false); inject("xpBaselineTicks", 1); plugin.onGameTick(new GameTick()); }
        void complete()
        {
            when(client.getSkillExperience(Skill.MINING)).thenReturn(1200);
            plugin.onStatChanged(new StatChanged(Skill.MINING, 1200, 10, 10));
        }
    }
}
