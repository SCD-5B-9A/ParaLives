package com.paralives.app.view.screens;

import com.paralives.app.presenter.AccountManager;
import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.Background;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.overlay.ThemedDialog;
import com.paralives.engine.network.NetworkRole;
import com.paralives.engine.save.SaveGames;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import java.awt.Color;
import java.awt.Font;
import java.awt.event.HierarchyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Pick a save slot before a split-screen or single-player game: continue a saved game, start a
 * new one in a slot, or delete a save. Slots are read from the database in the background.
 */
public class SaveSlotScreen extends BaseScreen {
    private static final int CARD_Y = 214;
    private static final int CARD_WIDTH = 280;
    private static final int CARD_HEIGHT = 316;
    private static final Color ERROR = new Color(255, 143, 154);

    private final AppPresenter presenter;
    private final SaveGames saves;
    private final JLabel modeLine;
    private final JLabel status = new JLabel(" ", SwingConstants.CENTER);
    private final List<SlotCard> cards = new ArrayList<>();
    private int requestId;

    /** The controls of one slot card. */
    private record SlotCard(int slot, JLabel summary, JButton primary, JButton fresh, JButton delete) {
    }

    public SaveSlotScreen(AppPresenter presenter) {
        this(presenter, new SaveGames());
    }

    SaveSlotScreen(AppPresenter presenter, SaveGames saves) {
        this.presenter = presenter;
        this.saves = saves;
        addCenteredTitle("Choose Save Slot", 36, 44);
        modeLine = addCenteredSubtitle(" ", 126, 19f);
        modeLine.setForeground(KenneyUiTheme.TEXT_GOLD);
        status.setFont(KenneyUiTheme.font(Font.BOLD, 18f));
        status.setForeground(KenneyUiTheme.TEXT_CREAM);
        status.setBounds(140, 164, 1000, 30);
        add(status);

        for (int slot = 1; slot <= SaveGames.SLOT_COUNT; slot++) {
            int x = 190 + (slot - 1) * (CARD_WIDTH + 20);
            add(KenneyUiTheme.createPlaqueLabel("Slot " + slot, x + 30, CARD_Y + 20, CARD_WIDTH - 60, 42, 21));

            JLabel summary = new JLabel(" ", SwingConstants.CENTER);
            summary.setFont(KenneyUiTheme.font(Font.PLAIN, 17f));
            summary.setForeground(KenneyUiTheme.TEXT_CREAM);
            summary.setVerticalAlignment(SwingConstants.TOP);
            summary.setBounds(x + 16, CARD_Y + 76, CARD_WIDTH - 32, 104);
            add(summary);

            JButton primary = createButton("New Game", x + 24, CARD_Y + 190, CARD_WIDTH - 48, 50);
            JButton fresh = createButton("New Game", x + 24, CARD_Y + 250, (CARD_WIDTH - 60) / 2, 44);
            JButton delete = createButton("Delete", x + 36 + (CARD_WIDTH - 60) / 2, CARD_Y + 250,
                    (CARD_WIDTH - 60) / 2, 44);
            fresh.setFont(KenneyUiTheme.font(Font.BOLD, 13f));
            delete.setFont(KenneyUiTheme.font(Font.BOLD, 15f));
            add(primary);
            add(fresh);
            add(delete);
            cards.add(new SlotCard(slot, summary, primary, fresh, delete));
            addCard(x, CARD_Y, CARD_WIDTH, CARD_HEIGHT);
        }

        JButton backButton = createButton("Back", 515, 570, 250, 54);
        backButton.addActionListener(event -> presenter.openMainMenu());
        add(backButton);

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refresh();
            }
        });
    }

    /** Re-reads the slots for the signed-in player and updates the cards. */
    void refresh() {
        modeLine.setText(presenter.getSlotRole() == NetworkRole.SOLO
                ? "Single player  •  " + presenter.getSwitchStrategyName() + " switching  •  Q switches kings"
                : "Split screen:  King 1 (top) W A S D + E      King 2 (bottom) Arrows + Enter");

        Optional<Long> playerId = presenter.getAccounts().playerId();
        if (playerId.isEmpty()) {
            showStatus("Saving needs an account or a guest saved in the database. You can still play; "
                    + "progress won't be saved.", KenneyUiTheme.TEXT_CREAM);
            for (SlotCard card : cards) {
                configure(card, "Not available offline", "Play (not saved)", () -> presenter.startNewGameInSlot(0),
                        false);
            }
            return;
        }

        showStatus("Loading your saves...", KenneyUiTheme.TEXT_CREAM);
        cards.forEach(card -> configure(card, "...", "New Game", () -> { }, false));
        cards.forEach(card -> card.primary().setEnabled(false));
        int request = ++requestId;
        long id = playerId.get();
        Background.run(() -> load(id), loaded -> {
            if (request == requestId && isShowing()) {
                show(loaded, id);
            }
        });
    }

    private record Loaded(List<SaveGames.SlotInfo> slots, String error) {
    }

    private Loaded load(long playerId) {
        try {
            return new Loaded(saves.listSlots(playerId), null);
        } catch (Throwable error) {
            return new Loaded(List.of(), "Can't read your saves. " + AccountManager.DATABASE_HINT);
        }
    }

    private void show(Loaded loaded, long playerId) {
        if (loaded.error() != null) {
            showStatus(loaded.error(), ERROR);
            for (SlotCard card : cards) {
                configure(card, "Unknown", "New Game", () -> presenter.startNewGameInSlot(card.slot()), false);
            }
            return;
        }
        showStatus(" ", KenneyUiTheme.TEXT_CREAM);
        for (SaveGames.SlotInfo info : loaded.slots()) {
            SlotCard card = cards.get(info.slot() - 1);
            if (info.isEmpty()) {
                configure(card, info.summary(), "New Game", () -> presenter.startNewGameInSlot(info.slot()), false);
            } else if (info.isLoadable()) {
                configure(card, info.summary(), "Continue",
                        () -> presenter.continueFromSlot(info.slot(), info.snapshot()), true);
            } else {
                configure(card, info.summary(), "New Game", () -> confirmNewGame(info.slot()), true);
                card.fresh().setVisible(false);
            }
            card.fresh().addActionListener(event -> confirmNewGame(info.slot()));
            card.delete().addActionListener(event -> confirmDelete(playerId, info.slot()));
        }
    }

    /** Sets a card's text and primary action; {@code used} shows the New Game / Delete row. */
    private void configure(SlotCard card, String summary, String primaryText, Runnable primaryAction,
                           boolean used) {
        card.summary().setText("<html><div style='text-align:center'>"
                + escape(summary).replace("\n", "<br>") + "</div></html>");
        resetListeners(card.primary());
        resetListeners(card.fresh());
        resetListeners(card.delete());
        card.primary().setText(primaryText);
        card.primary().setEnabled(true);
        card.primary().addActionListener(event -> primaryAction.run());
        card.fresh().setVisible(used);
        card.delete().setVisible(used);
    }

    private static void resetListeners(JButton button) {
        for (var listener : button.getActionListeners()) {
            // Keep the theme's click sound (an anonymous lambda from KenneyUiTheme); drop ours.
            if (listener.getClass().getName().contains("SaveSlotScreen")) {
                button.removeActionListener(listener);
            }
        }
    }

    private void confirmNewGame(int slot) {
        boolean confirmed = ThemedDialog.create(this, "New Game")
                .line("Start a new game in Slot " + slot + "?")
                .line("The game saved there will be replaced the next time you save.")
                .buttons("Start New Game", "Cancel")
                .show().filter("Start New Game"::equals).isPresent();
        if (confirmed) {
            presenter.startNewGameInSlot(slot);
        }
    }

    private void confirmDelete(long playerId, int slot) {
        boolean confirmed = ThemedDialog.create(this, "Delete Save")
                .line("Delete the game saved in Slot " + slot + "? This can't be undone.")
                .buttons("Delete", "Cancel")
                .show().filter("Delete"::equals).isPresent();
        if (!confirmed) {
            return;
        }
        showStatus("Deleting...", KenneyUiTheme.TEXT_CREAM);
        Background.run(() -> {
            try {
                saves.delete(playerId, slot);
                return null;
            } catch (Throwable error) {
                return "Couldn't delete the save. " + AccountManager.DATABASE_HINT;
            }
        }, error -> {
            if (error != null) {
                showStatus(error, ERROR);
            } else {
                refresh();
            }
        });
    }

    private void showStatus(String text, Color color) {
        status.setForeground(color);
        status.setText(text);
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
