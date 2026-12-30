package com.activegoals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.runelite.api.Skill;

/** Versioned, profile-scoped completion records. Malformed data must never be overwritten. */
final class CompletedGoalHistory
{
    static final String KEY = "completedGoalHistory";
    private final Map<String, Entry> entries = new LinkedHashMap<>();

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

        boolean matches(GoalTracker.Goal goal)
        {
            return id.equals(goal.id) && skill == goal.skill && startXp == goal.startXp
                && targetXp == goal.targetXp && targetLevel == goal.targetLevel
                && compatible(createdAtEpochMillis, goal.createdAtEpochMillis)
                && compatible(completedAtEpochMillis, goal.completedAtEpochMillis);
        }

        // Active saves omit completion dates, and older goals may lack creation dates.
        private static boolean compatible(Long first, Long second)
        {
            return first == null || second == null || first.equals(second);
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
            if (p.length != 7 || p[0].isEmpty() || history.contains(p[0]))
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
            history.add(new Entry(p[0], skill, start, target, level, created, completed));
        }
        return history;
    }

    String encode()
    {
        StringBuilder result = new StringBuilder("v1");
        for (Entry e : entries.values())
            result.append(';').append(e.id).append(',').append(e.skill.name()).append(',')
                .append(e.startXp).append(',').append(e.targetXp).append(',').append(e.targetLevel).append(',')
                .append(e.createdAtEpochMillis == null ? "" : e.createdAtEpochMillis).append(',')
                .append(e.completedAtEpochMillis == null ? "" : e.completedAtEpochMillis);
        return result.toString();
    }

    boolean contains(String id) { return entries.containsKey(id); }
    void add(Entry entry) { entries.putIfAbsent(entry.id, entry); }
    void remove(String id) { entries.remove(id); }

    boolean matches(GoalTracker.Goal goal)
    {
        Entry entry = entries.get(goal.id);
        return entry != null && entry.matches(goal);
    }

    boolean alreadySaved(GoalTracker.Goal goal)
    {
        Entry entry = entries.get(goal.id);
        return entry != null && entry.matches(goal)
            && (entry.createdAtEpochMillis != null || goal.createdAtEpochMillis == null)
            && (entry.completedAtEpochMillis != null || goal.completedAtEpochMillis == null);
    }

    void record(GoalTracker.Goal goal)
    {
        Entry previous = entries.get(goal.id);
        Long created = goal.createdAtEpochMillis;
        Long completed = goal.completedAtEpochMillis;
        if (previous != null)
        {
            if (previous.matches(goal))
            {
                if (created == null) created = previous.createdAtEpochMillis;
                if (completed == null) completed = previous.completedAtEpochMillis;
            }
            else
            {
                // Preserve both records in one write. Keep the active ID stable for retries.
                String id;
                do { id = UUID.randomUUID().toString(); } while (contains(id));
                add(new Entry(id, previous.skill, previous.startXp, previous.targetXp, previous.targetLevel,
                    previous.createdAtEpochMillis, previous.completedAtEpochMillis));
            }
        }
        entries.put(goal.id, new Entry(goal.id, goal.skill, goal.startXp, goal.targetXp, goal.targetLevel,
            created, completed));
    }

    List<Entry> entries()
    {
        List<Entry> snapshot = new ArrayList<>(entries.values());
        snapshot.sort(Comparator.comparing((Entry e) -> e.completedAtEpochMillis,
            Comparator.nullsLast(Comparator.reverseOrder())));
        return snapshot;
    }
}
