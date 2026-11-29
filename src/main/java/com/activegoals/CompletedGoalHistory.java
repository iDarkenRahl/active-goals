package com.activegoals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.runelite.api.Skill;

/** Versioned, profile-scoped completion records. Malformed data must never be overwritten. */
final class CompletedGoalHistory
{
    static final String KEY = "completedGoalHistory";
    private final List<Entry> entries = new ArrayList<>();
    private final Set<String> ids = new HashSet<>();

    static final class Entry
    {
        final String id;
        final Skill skill;
        final int startXp;
        final long targetXp;
        final int targetLevel;
        final Long createdAtEpochMillis;
        final Long completedAtEpochMillis;

        Entry(String id, Skill skill, int startXp, long targetXp, int targetLevel, Long created, Long completed)
        {
            this.id = id;
            this.skill = skill;
            this.startXp = startXp;
            this.targetXp = targetXp;
            this.targetLevel = targetLevel;
            this.createdAtEpochMillis = created;
            this.completedAtEpochMillis = completed;
        }

        static Entry fromGoal(GoalTracker.Goal goal, Long completed)
        {
            return new Entry(goal.id, goal.skill, goal.startXp, goal.targetXp, goal.targetLevel,
                goal.createdAtEpochMillis, completed);
        }
    }

    static CompletedGoalHistory decode(String value)
    {
        CompletedGoalHistory history = new CompletedGoalHistory();
        if (value == null || value.isEmpty()) return history;
        String[] records = value.split(";", -1);
        if (!"v1".equals(records[0])) throw new IllegalArgumentException("Unknown completion history format");
        for (int i = 1; i < records.length; i++)
        {
            String[] p = records[i].split(",", -1);
            if (p.length != 7 || p[0].isEmpty() || !history.ids.add(p[0]))
                throw new IllegalArgumentException("Invalid completion history entry");
            Skill skill = Skill.valueOf(p[1]);
            int start = Integer.parseInt(p[2]);
            long target = Long.parseLong(p[3]);
            int level = Integer.parseInt(p[4]);
            Long created = p[5].isEmpty() ? null : Long.valueOf(p[5]);
            Long completed = p[6].isEmpty() ? null : Long.valueOf(p[6]);
            if (skill == Skill.OVERALL || start < 0 || target < 1 || target > 200_000_000L
                || level < 0 || level > 126)
                throw new IllegalArgumentException("Invalid completion history values");
            history.entries.add(new Entry(p[0], skill, start, target, level, created, completed));
        }
        return history;
    }

    String encode()
    {
        StringBuilder result = new StringBuilder("v1");
        for (Entry e : entries)
            result.append(';').append(e.id).append(',').append(e.skill.name()).append(',')
                .append(e.startXp).append(',').append(e.targetXp).append(',').append(e.targetLevel).append(',')
                .append(e.createdAtEpochMillis == null ? "" : e.createdAtEpochMillis).append(',')
                .append(e.completedAtEpochMillis == null ? "" : e.completedAtEpochMillis);
        return result.toString();
    }

    boolean contains(String id) { return ids.contains(id); }
    void add(Entry entry) { if (ids.add(entry.id)) entries.add(entry); }
    void remove(String id)
    {
        if (ids.remove(id)) entries.removeIf(entry -> entry.id.equals(id));
    }
    List<Entry> entries()
    {
        List<Entry> snapshot = new ArrayList<>(entries);
        snapshot.sort(Comparator.comparing((Entry e) -> e.completedAtEpochMillis,
            Comparator.nullsLast(Comparator.reverseOrder())));
        return snapshot;
    }
}
