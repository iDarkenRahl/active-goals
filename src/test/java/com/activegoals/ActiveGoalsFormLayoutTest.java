package com.activegoals;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.JProgressBar;
import javax.swing.JToolTip;
import javax.swing.SwingUtilities;
import javax.swing.JTextField;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ActiveGoalsFormLayoutTest
{
    @Test
    void informationCardTogglesWhileLoggedOutAndRemainsOpenAcrossTabs() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        when(plugin.individualGoals()).thenReturn(java.util.Collections.emptyList());
        when(plugin.completedGoals()).thenReturn(java.util.Collections.emptyList());
        when(plugin.goalDataReady()).thenReturn(false);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> {
                JButton info = button(panel, "Plugin information");
                assertEquals("Plugin information", info.getAccessibleContext().getAccessibleName());
                JLabel version = descendants(panel, JLabel.class).stream()
                    .filter(label -> ("Version: " + ActiveGoalsConfig.VERSION).equals(label.getText()))
                    .findFirst().orElseThrow();
                version.setSize(version.getPreferredSize());
                java.awt.image.BufferedImage textImage = new java.awt.image.BufferedImage(
                    version.getWidth(), version.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D graphics = textImage.createGraphics();
                try
                {
                    graphics.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
                    version.paint(graphics);
                }
                finally { graphics.dispose(); }
                int paintedPixels = 0;
                for (int y = 0; y < textImage.getHeight(); y++)
                    for (int x = 0; x < textImage.getWidth(); x++)
                    {
                        int pixel = textImage.getRGB(x, y);
                        if ((pixel >>> 24) != 0)
                        {
                            assertEquals(version.getForeground().getRGB(), pixel,
                                "Information text should render in its configured color without color fringes");
                            paintedPixels++;
                        }
                    }
                assertTrue(paintedPixels > 0);
                Container block = version.getParent().getParent();
                assertFalse(block.isVisible());
                info.doClick(0);
                assertTrue(block.isVisible());
                assertTrue(hasLabel(panel, "Plugins Created By: iDarkenRahl"));
                assertTrue(hasLabel(panel, "- Active Goals"));
                assertTrue(hasLabel(panel, "- Slayer Tracker"));
                descendants(panel, javax.swing.JToggleButton.class).stream()
                    .filter(tab -> "Completed".equals(tab.getText())).findFirst().orElseThrow().doClick(0);
                assertTrue(block.isVisible());
            });
            SwingUtilities.invokeAndWait(() -> {
                JLabel version = descendants(panel, JLabel.class).stream()
                    .filter(label -> ("Version: " + ActiveGoalsConfig.VERSION).equals(label.getText()))
                    .findFirst().orElseThrow();
                assertTrue(version.getParent().getParent().isVisible());
                button(panel, "Plugin information").doClick(0);
                assertFalse(version.getParent().getParent().isVisible());
            });
        }
        finally { SwingUtilities.invokeAndWait(panel::stop); }
    }

    @Test
    void emptyCompletedTabDoesNotShowActiveDashboard() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        when(plugin.individualGoals()).thenReturn(java.util.Collections.emptyList());
        when(plugin.completedGoals()).thenReturn(java.util.Collections.emptyList());
        when(plugin.goalDataReady()).thenReturn(true);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> descendants(panel, javax.swing.JToggleButton.class).stream()
                .filter(button -> "Completed".equals(button.getText())).findFirst().orElseThrow().doClick(0));
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(hasLabel(panel, "No completed goals yet."));
                assertTrue(hasLabel(panel, "Completed: 0"));
                assertFalse(hasLabel(panel, "Session Overview"));
            });
        }
        finally { SwingUtilities.invokeAndWait(panel::stop); }
    }

    @Test
    void completedTabShowsHistoryAndResetsToActiveForProfileChanges() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        when(plugin.individualGoals()).thenReturn(java.util.Collections.emptyList());
        when(plugin.completedGoals()).thenReturn(java.util.List.of(
            new CompletedGoalHistory.Entry("history-id", Skill.MINING, 1000, 2000, 0, null, null)));
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(hasLabel(panel, "Session Overview"));
                descendants(panel, javax.swing.JToggleButton.class).stream()
                    .filter(button -> "Completed".equals(button.getText())).findFirst().orElseThrow().doClick(0);
            });
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(hasLabel(panel, "Session Overview"));
                assertTrue(hasLabel(panel, "Mining"));
                assertTrue(hasLabel(panel, "Completed: 1"));
                assertTrue(hasLabel(panel, "Created:"));
                assertTrue(hasLabel(panel, "Completed:"));
                button(panel, "Remove completed goal").doClick(0);
            });
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(hasLabel(panel, "Remove this goal?"));
                button(panel, "Cancel").doClick(0);
            });
            SwingUtilities.invokeAndWait(panel::clearGoalInteractionState);
            SwingUtilities.invokeAndWait(() -> { });
            SwingUtilities.invokeAndWait(() -> assertTrue(hasLabel(panel, "Session Overview")));
        }
        finally { SwingUtilities.invokeAndWait(panel::stop); }
    }

    @Test
    void completedStatusFitsBelowHeaderInEveryCardView() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        GoalTracker.Goal goal = tracker.add(Skill.CONSTRUCTION, 1000, 2000, 1);
        goal.expandedAtNanos = 10_000_000_000L;
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        when(plugin.goalClockNanos()).thenReturn(11_000_000_000L);
        when(plugin.getGoalCardExpansionSeconds()).thenReturn(60);
        when(client.getSkillExperience(Skill.CONSTRUCTION)).thenReturn(2000);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(hasLabel(panel, "Completed"));
                assertTrue(hasLabel(panel, "Current Xp:"));
                assertTrue(hasLabel(panel, "Goal Progress:"));
                assertFalse(descendants(panel, javax.swing.JProgressBar.class).isEmpty());
                goal.completed = true;
                goal.completedAtNanos = 11_000_000_000L;
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> {
                assertCompletedHeaderFits(panel);
                assertTrue(hasLabel(panel, "Created:"));
                assertFalse(hasLabel(panel, "Goal Progress:"));
                assertTrue(descendants(panel, javax.swing.JProgressBar.class).isEmpty());
                assertFalse(hasLabel(panel, "Current Xp:"));
                assertFalse(hasLabel(panel, "Xp Remaining:"));
                assertFalse(hasLabel(panel, "Xp/hour:"));
                assertFalse(hasLabel(panel, "Session Xp:"));
                assertFalse(hasLabel(panel, "ETA:"));
                assertTrue(descendants(panel, JButton.class).stream().noneMatch(button ->
                    "Collapse goal".equals(button.getToolTipText()) || "Expand goal".equals(button.getToolTipText())));
                goal.expandedAtNanos = 0;
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> {
                assertCompletedHeaderFits(panel);
                assertTrue(hasLabel(panel, "Created:"));
                button(panel, "Remove Goal").doClick(0);
            });
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(hasLabel(panel, "Remove this goal?"));
                assertCompletedHeaderFits(panel);
            });
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    private static void assertCompletedHeaderFits(ActiveGoalsPanel panel)
    {
        JLabel status = descendants(panel, JLabel.class).stream()
            .filter(label -> "Completed".equals(label.getText())).findFirst().orElseThrow();
        assertNotNull(status.getIcon(), "Completed status should show a check mark");
        assertEquals(new java.awt.Color(105, 210, 105), status.getForeground());
        Container card = status.getParent();
        card.setSize(220, card.getPreferredSize().height);
        layoutRecursively(card);
        JLabel skill = descendants(card, JLabel.class).stream()
            .filter(label -> "Construction".equals(label.getText())).findFirst().orElseThrow();
        assertTrue(status.getWidth() >= status.getPreferredSize().width, "Completion text should fit");
        assertTrue(status.getY() >= skill.getParent().getY() + skill.getParent().getHeight(),
            "Completion status should be below the header");
        for (JButton control : descendants(skill.getParent(), JButton.class))
            assertTrue(control.getX() + control.getWidth() <= control.getParent().getWidth(),
                "Header controls should fit");
    }

    private static void layoutRecursively(Container container)
    {
        container.doLayout();
        for (Component child : container.getComponents())
            if (child instanceof Container) layoutRecursively((Container) child);
    }

    @Test
    void staleCreateFormCannotCreateGoalAfterProfileSwitch() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        when(plugin.individualGoals()).thenReturn(new GoalTracker().goals());
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        when(plugin.goalActionSession()).thenReturn(1L);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> button(panel, "Add Goal").doClick(0));
            SwingUtilities.invokeAndWait(() -> {
                descendants(panel, JComboBox.class).get(0).setSelectedItem(Skill.MINING);
                descendants(panel, JTextField.class).get(0).setText("20");
                when(plugin.goalActionSession()).thenReturn(2L);
                doThrow(new IllegalStateException("Profile changed.")).when(plugin).requireGoalAction(1L);
                button(panel, "Create Goal").doClick(0);
            });
            SwingUtilities.invokeAndWait(() -> { });
            verify(plugin, never()).addIndividualGoal(any(), anyInt(), anyLong());
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(hasLabel(panel, "Profile changed."));
                assertTrue(descendants(panel, JTextField.class).isEmpty());
                assertTrue(button(panel, "Add Goal").isEnabled());
                button(panel, "Add Goal").doClick(0);
            });
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(button(panel, "Create Goal").isEnabled());
                assertTrue(button(panel, "Cancel").isEnabled());
            });
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    @Test
    void staleGoalCardActionsDoNotMutateGoals() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        GoalTracker.Goal goal = tracker.add(Skill.MINING, 1000, 2000, 1);
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(client.getSkillExperience(Skill.MINING)).thenReturn(1000);
        when(plugin.goalDataReady()).thenReturn(true);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        doThrow(new IllegalStateException("Profile changed.")).when(plugin).requireGoalAction(anyLong());
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> button(panel, "Expand goal").doClick(0));
            SwingUtilities.invokeAndWait(() -> button(panel, "Remove Goal").doClick(0));
            SwingUtilities.invokeAndWait(() -> button(panel, "Remove Goal").doClick(0));
            SwingUtilities.invokeAndWait(() -> { });
            verify(plugin, never()).setIndividualGoalCollapsed(eq(goal.id), anyBoolean());
            verify(plugin, never()).removeIndividualGoal(goal.id);
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    @Test
    void emptyStateTracksReadinessFormsAndGoalRecords() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(client.getSkillExperience(Skill.MINING)).thenReturn(1500);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(hasLabel(panel, "Log in to add goals."));
                assertFalse(hasEmptyState(panel));
                when(plugin.goalDataReady()).thenReturn(true);
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(hasEmptyState(panel));
                button(panel, "Add Goal").doClick(0);
            });
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(hasEmptyState(panel));
                button(panel, "Cancel").doClick(0);
            });
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(hasEmptyState(panel));
                tracker.add(Skill.MINING, 1000, 2500, 0);
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(hasEmptyState(panel));
                assertEquals(1, descendants(panel, JProgressBar.class).size());
                tracker.goals().get(0).targetXp = 0;
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(hasEmptyState(panel));
                assertTrue(descendants(panel, JProgressBar.class).isEmpty());
                tracker.remove(tracker.goals().get(0).id);
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> assertTrue(hasEmptyState(panel)));
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    @Test
    void corruptedSavePlaceholderIsNotAnEmptyState() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        GoalTracker tracker = GoalTracker.decode("unreadable");
        assertEquals(1, tracker.goals().size());
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.goalDataReady()).thenReturn(true);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(hasEmptyState(panel));
                assertTrue(hasLabel(panel, "Corrupted Save"));
            });
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    private static boolean hasEmptyState(Container panel)
    {
        return hasLabel(panel, "No goals yet. Select + to add one.");
    }

    private static boolean hasLabel(Container panel, String text)
    {
        return descendants(panel, JLabel.class).stream().anyMatch(label -> text.equals(label.getText()));
    }

    @Test
    void hoveredGoalTooltipRebindsToUpdatedBarOnRefresh() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        tracker.add(Skill.MINING, 100_000, 350_000, 0);
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        when(client.getSkillExperience(Skill.MINING)).thenReturn(150_000, 160_000);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        Field tooltipField = ActiveGoalsPanel.class.getDeclaredField("progressTooltip");
        tooltipField.setAccessible(true);
        JToolTip tooltip = (JToolTip) tooltipField.get(panel);
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> {
                JProgressBar original = descendants(panel, JProgressBar.class).get(0);
                original.dispatchEvent(new MouseEvent(original, MouseEvent.MOUSE_ENTERED,
                    0, 0, 1, 1, 0, false));
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> {
                JProgressBar updated = descendants(panel, JProgressBar.class).get(0);
                assertSame(updated, tooltip.getComponent());
                assertEquals("60,000 / 250,000 XP", tooltip.getTipText());
            });
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    @Test
    void progressTooltipUsesGoalXpAndTracksTargetAndCurrentXp() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        GoalTracker.Goal goal = tracker.add(Skill.MINING, 100_000, 350_000, 0);
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        when(client.getSkillExperience(Skill.MINING)).thenReturn(150_000, 90_000, 400_000);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> {
                assertEquals("50,000 / 250,000 XP", descendants(panel, JProgressBar.class).get(0).getToolTipText());
                goal.targetXp = 300_000;
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> {
                assertEquals("0 / 200,000 XP", descendants(panel, JProgressBar.class).get(0).getToolTipText());
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> assertEquals("200,000 / 200,000 XP",
                descendants(panel, JProgressBar.class).get(0).getToolTipText()));
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    @Test
    void inlineRemovalSurvivesRefreshAndTargetsOnlyTheSelectedGoal() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        GoalTracker.Goal other = tracker.add(Skill.MINING, 1000, 2500, 0);
        GoalTracker.Goal selected = tracker.add(Skill.MINING, 1000, 2500, 0);
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        when(client.getSkillExperience(Skill.MINING)).thenReturn(1500);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        doAnswer(call -> { tracker.remove(call.getArgument(0)); return null; })
            .when(plugin).removeIndividualGoal(anyString());
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> button(panel, "Remove Goal").doClick(0));
            SwingUtilities.invokeAndWait(() ->
            {
                assertFalse(button(panel, "Add Goal").isEnabled());
                assertTrue(descendants(panel, JButton.class).stream()
                    .filter(b -> "Remove Goal".equals(b.getToolTipText()))
                    .noneMatch(JButton::isEnabled));
                assertFalse(button(panel, "Edit Goal").isEnabled());
                JButton cancel = button(panel, "Cancel");
                assertEquals("Remove Goal", ((JButton) cancel.getParent().getComponent(0)).getText());
                assertSame(cancel, cancel.getParent().getComponent(1));
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() -> button(panel, "Cancel").doClick(0));
            SwingUtilities.invokeAndWait(() -> button(panel, "Remove Goal").doClick(0));
            SwingUtilities.invokeAndWait(() -> descendants(panel, JButton.class).stream()
                .filter(b -> "Remove Goal".equals(b.getText())).findFirst().orElseThrow().doClick(0));
            verify(plugin).removeIndividualGoal(selected.id);
            assertEquals(List.of(other), tracker.goals());
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    @Test
    void pencilOnCollapsedGoalOpensTheSharedEditorForThatGoal() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        GoalTracker.Goal finished = tracker.add(Skill.MINING, 1000, 1500, 0);
        finished.completed = true;
        GoalTracker.Goal editable = tracker.add(Skill.MINING, 1000, 2500, 0);
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        when(client.getSkillExperience(Skill.MINING)).thenReturn(1500);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));

        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() ->
            {
                List<JButton> buttons = descendants(panel, JButton.class);
                assertEquals(1, buttons.stream().filter(b -> "Edit Goal".equals(b.getToolTipText())).count());
                JButton pencil = button(panel, "Edit Goal");
                Container controls = pencil.getParent();
                assertSame(button(panel, "Remove Goal"), controls.getComponent(1));
                pencil.doClick(0);
            });
            SwingUtilities.invokeAndWait(() ->
            {
                assertFalse(button(panel, "Add Goal").isEnabled());
                assertFalse(button(panel, "Edit Goal").isEnabled());
                assertFalse(button(panel, "Remove Goal").isEnabled());
                JButton cancel = button(panel, "Cancel");
                assertEquals("Save Changes", ((JButton) cancel.getParent().getComponent(0)).getText());
                assertSame(cancel, cancel.getParent().getComponent(1));
                JComboBox<?> mode = descendants(panel, JComboBox.class).get(0);
                JTextField amount = descendants(panel, JTextField.class).get(0);
                assertEquals("Xp", mode.getSelectedItem());
                assertEquals("2,500", amount.getText());
                mode.setSelectedItem("Level");
                amount.setText("20");
                button(panel, "Save Changes").doClick(0);
            });
            verify(plugin).editIndividualGoal(editable.id, 20, ActiveGoalsPlugin.xpForLevel(20));
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    @Test
    void confirmationClosesWhenCompletedGoalDisappears() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        GoalTracker.Goal goal = tracker.add(Skill.MINING, 1000, 1500, 0);
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        when(client.getSkillExperience(Skill.MINING)).thenReturn(1400);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> button(panel, "Remove Goal").doClick(0));
            SwingUtilities.invokeAndWait(() ->
            {
                goal.completed = true;
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() ->
            {
                assertTrue(button(panel, "Cancel").isEnabled());
                tracker.remove(goal.id);
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() ->
            {
                assertTrue(button(panel, "Add Goal").isEnabled());
                assertTrue(descendants(panel, JButton.class).stream().noneMatch(b -> "Cancel".equals(b.getText())));
            });
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }

    @Test
    void goalFormIsLeftAlignedAndKeepsControlsAtUsableHeight() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
            try
            {
                ActiveGoalsPanel panel = new ActiveGoalsPanel(mock(ActiveGoalsPlugin.class), mock(SkillIconManager.class));
                Class<?> goal = Class.forName(ActiveGoalsPanel.class.getName() + "$GoalSnapshot");
                Method method = ActiveGoalsPanel.class.getDeclaredMethod("createGoalForm", goal, long.class);
                method.setAccessible(true);
                JPanel form = (JPanel) method.invoke(panel, null, 0L);
                assertEquals(Component.LEFT_ALIGNMENT, form.getAlignmentX());
                for (Component child : form.getComponents())
                {
                    if (child instanceof javax.swing.JComboBox || child instanceof JPanel)
                        assertTrue(child.getMaximumSize().height <= child.getPreferredSize().height + 2,
                            "Controls should not stretch vertically");
                }
            }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
    }

    @Test
    void refreshKeepsOpenFormAndCompletedGoalSummary() throws Exception
    {
        ActiveGoalsPlugin plugin = mock(ActiveGoalsPlugin.class);
        Client client = mock(Client.class);
        GoalTracker tracker = new GoalTracker();
        GoalTracker.Goal goal = tracker.add(Skill.MINING, 1000, 2000, 1);
        goal.completed = true;
        goal.rateXp = 1000;
        goal.ratePeriodStartNanos = 1_000_000_000L;
        goal.completedAtNanos = 121_000_000_000L;
        goal.expandedAtNanos = goal.completedAtNanos;
        when(plugin.individualGoals()).thenReturn(tracker.goals());
        when(plugin.getClient()).thenReturn(client);
        when(plugin.goalDataReady()).thenReturn(true);
        when(plugin.goalClockNanos()).thenReturn(181_000_000_000L, 241_000_000_000L, 301_000_000_000L);
        when(plugin.getGoalCardExpansionSeconds()).thenReturn(1000);
        when(client.getSkillExperience(Skill.MINING)).thenReturn(2000);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
            .when(plugin).runOnClientThread(any(Runnable.class));
        ActiveGoalsPanel panel = new ActiveGoalsPanel(plugin, mock(SkillIconManager.class));
        try
        {
            SwingUtilities.invokeAndWait(panel::start);
            SwingUtilities.invokeAndWait(() -> button(panel, "Add Goal").doClick(0));
            SwingUtilities.invokeAndWait(() ->
            {
                JTextField input = descendants(panel, JTextField.class).get(0);
                input.setText("12345");
                input.setCaretPosition(2);
                panel.requestRefresh();
            });
            SwingUtilities.invokeAndWait(() ->
            {
                JTextField input = descendants(panel, JTextField.class).get(0);
                assertEquals("12345", input.getText());
                assertEquals(2, input.getCaretPosition());
                assertTrue(hasLabel(panel, "Completed"));
                assertTrue(hasLabel(panel, "Created:"));
                assertFalse(hasLabel(panel, "Xp/hour:"));
            });
        }
        finally
        {
            SwingUtilities.invokeAndWait(panel::stop);
        }
    }
    private static JButton button(Container parent, String name)
    {
        return descendants(parent, JButton.class).stream()
            .filter(b -> name.equals(b.getToolTipText()) || name.equals(b.getText()))
            .findFirst().orElseThrow();
    }

    private static <T extends Component> List<T> descendants(Container parent, Class<T> type)
    {
        List<T> matches = new ArrayList<>();
        for (Component child : parent.getComponents())
        {
            if (type.isInstance(child)) matches.add(type.cast(child));
            if (child instanceof Container) matches.addAll(descendants((Container) child, type));
        }
        return matches;
    }
}
