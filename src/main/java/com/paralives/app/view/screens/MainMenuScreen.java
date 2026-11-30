package com.paralives.app.view.screens;

import com.paralives.app.presenter.AppPresenter;
import com.paralives.app.view.BaseScreen;
import com.paralives.app.view.assets.KenneyUiTheme;
import com.paralives.app.view.overlay.AdminPanelFrame;
import com.paralives.app.view.overlay.ThemedDialog;
import com.paralives.engine.network.CoopLink;

import javax.swing.JButton;
import javax.swing.JLabel;
import java.awt.event.HierarchyEvent;
import java.util.List;
import java.util.Optional;

public class MainMenuScreen extends BaseScreen {
    private static final int CARD_Y = 236;
    private static final int CARD_HEIGHT = 400;

    private final AppPresenter presenter;
    private final JLabel welcome;

    public MainMenuScreen(AppPresenter presenter) {
        this.presenter = presenter;
        addCenteredTitle("ParaLives", 46, 54);
        addCenteredSubtitle("Two lives. Two worlds. One mission.", 138, 22f);
        welcome = addCenteredSubtitle(" ", 176, 19f);
        welcome.setForeground(KenneyUiTheme.TEXT_GOLD);

        // Left card: ways to play.
        int leftX = 230;
        add(KenneyUiTheme.createPlaqueLabel("Play", leftX + 40, CARD_Y + 24, 320, 44, 22));
        addMenuButton("Single Player", "Control both kings, switch with Q", leftX + 40, CARD_Y + 82,
                this::chooseSoloMode);
        addMenuButton("One Keyboard", "Two players, split screen", leftX + 40, CARD_Y + 160,
                presenter::openSaveSlots);
        addMenuButton("Host LAN Game", "You are King 1 (Realm 1)", leftX + 40, CARD_Y + 238,
                this::hostGame);
        addMenuButton("Join LAN Game", "You are King 2 (Realm 2)", leftX + 40, CARD_Y + 316,
                this::joinGame);
        addCard(leftX, CARD_Y, 400, CARD_HEIGHT);

        // Right card: everything else.
        int rightX = 650;
        add(KenneyUiTheme.createPlaqueLabel("Kingdom", rightX + 40, CARD_Y + 24, 320, 44, 22));
        List<String> labels = List.of("Leaderboard", "Settings", "Admin Panel", "Log Out");
        List<Runnable> actions = List.of(
                presenter::openLeaderboard,
                presenter::openSettings,
                () -> new AdminPanelFrame().setVisible(true),
                presenter::logout);
        for (int i = 0; i < labels.size(); i++) {
            JButton button = createButton(labels.get(i), rightX + 40, CARD_Y + 92 + i * 74, 320, 54);
            Runnable action = actions.get(i);
            button.addActionListener(event -> action.run());
            add(button);
        }
        addCard(rightX, CARD_Y, 400, CARD_HEIGHT);

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                refreshWelcome();
            }
        });
    }

    private void addMenuButton(String title, String hint, int x, int y, Runnable action) {
        JButton button = createButton("<html><center>" + title
                + "<br><span style='font-size:80%'>" + hint + "</span></center></html>", x, y, 320, 68);
        button.addActionListener(event -> action.run());
        add(button);
    }

    private void refreshWelcome() {
        var accounts = presenter.getAccounts();
        if (!accounts.isSignedIn()) {
            welcome.setText(" ");
        } else if (accounts.isGuest() && accounts.playerId().isEmpty()) {
            welcome.setText("Welcome, " + accounts.displayName() + "  (offline guest: times won't be saved)");
        } else {
            welcome.setText("Welcome, " + accounts.displayName() + (accounts.isGuest() ? "  (guest)" : ""));
        }
    }

    /** Single player picks how switching between the kings works (Strategy pattern). */
    private void chooseSoloMode() {
        ThemedDialog dialog = ThemedDialog.create(this, "Single Player")
                .line("You control both kings. Press Q to switch between them and their realms.")
                .line("Choose how switching works:");
        List<String> names = new java.util.ArrayList<>();
        for (var option : com.paralives.engine.switching.SwitchStrategies.options(
                com.paralives.app.view.realm.RealmCatalog.RIFTS)) {
            dialog.line(option.name() + ": " + option.description());
            names.add(option.name());
        }
        names.add("Cancel");
        dialog.buttons(names.toArray(String[]::new))
                .show()
                .filter(choice -> !"Cancel".equals(choice))
                .ifPresent(presenter::openSoloSaveSlots);
    }

    private void hostGame() {
        List<String> addresses = CoopLink.localNetworkAddresses();
        String ip = addresses.isEmpty() ? "no network found" : String.join("  or  ", addresses);
        ThemedDialog dialog = ThemedDialog.create(this, "Host LAN Game")
                .line("You'll play King 1 in Realm 1.")
                .line("Your IP address: " + ip)
                .line("Tell the other player this IP and the port below.")
                .field("Port", String.valueOf(presenter.getNetworkPort()))
                .buttons("Host", "Cancel");
        if (!dialog.show().filter("Host"::equals).isPresent()) {
            return;
        }
        parsePort(dialog.value("Port")).ifPresent(presenter::hostGame);
    }

    private void joinGame() {
        ThemedDialog dialog = ThemedDialog.create(this, "Join LAN Game")
                .line("You'll play King 2 in Realm 2. Enter what the host's screen shows.")
                .field("Host IP address", presenter.getNetworkHostAddress())
                .field("Port", String.valueOf(presenter.getNetworkPort()))
                .buttons("Join", "Cancel");
        if (!dialog.show().filter("Join"::equals).isPresent()) {
            return;
        }
        String address = dialog.value("Host IP address");
        if (address.isBlank()) {
            ThemedDialog.message(this, "Join LAN Game", "Enter the host's IP address, for example 192.168.1.36.");
            return;
        }
        parsePort(dialog.value("Port")).ifPresent(port -> presenter.joinGame(address, port));
    }

    private Optional<Integer> parsePort(String text) {
        try {
            int port = Integer.parseInt(text.trim());
            if (port >= 1024 && port <= 65535) {
                return Optional.of(port);
            }
        } catch (NumberFormatException ignored) {
            // fall through to the message
        }
        ThemedDialog.message(this, "Invalid Port", "Use a port number between 1024 and 65535, for example "
                + CoopLink.DEFAULT_PORT + ".");
        return Optional.empty();
    }
}
