package com.paralives.app.presenter;

import com.paralives.app.navigation.ScreenNavigator;
import com.paralives.app.view.ScreenNames;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppPresenterTest {
    @Test
    void finishIntroAsksNewPlayersToSignIn() {
        RecordingNavigator navigator = new RecordingNavigator();
        AppPresenter presenter = new AppPresenter(navigator);

        presenter.openIntro();
        presenter.finishIntro();

        assertEquals(List.of(ScreenNames.INTRO, ScreenNames.LOGIN), navigator.screens);
    }

    @Test
    void playAnimationDelegatesToNavigator() {
        RecordingNavigator navigator = new RecordingNavigator();
        AppPresenter presenter = new AppPresenter(navigator);
        AtomicBoolean completed = new AtomicBoolean(false);

        presenter.playAnimation("scene1.mp4", () -> completed.set(true));

        assertEquals("scene1.mp4", navigator.lastAnimation);
        assertTrue(completed.get());
    }

    @Test
    void playPathAnimationForwardsPromptAndImmediateAdvanceFlag() {
        RecordingNavigator navigator = new RecordingNavigator();
        AppPresenter presenter = new AppPresenter(navigator);
        AtomicBoolean completed = new AtomicBoolean(false);
        Path puzzlePath = Path.of("resources", "Media", "Puzzles", "puzzle1.mp4");

        presenter.playAnimation(puzzlePath, "Press Enter to start...", true, () -> completed.set(true));

        assertEquals(puzzlePath, navigator.lastPath);
        assertEquals("Press Enter to start...", navigator.lastPrompt);
        assertTrue(navigator.lastImmediateAdvance);
        assertTrue(completed.get());
    }

    @Test
    void startingAGameBeginsANewSessionAndMenusEndIt() {
        RecordingNavigator navigator = new RecordingNavigator();
        AppPresenter presenter = new AppPresenter(navigator);
        List<String> events = new ArrayList<>();
        presenter.setGameSessionListener(() -> events.add("end"));

        long before = presenter.getGameSessionId();
        presenter.hostGame(54545);
        assertEquals(com.paralives.engine.network.NetworkRole.HOST, presenter.getNetworkRole());
        long hosted = presenter.getGameSessionId();
        assertTrue(hosted != before);

        presenter.openGame(); // returning from a cutscene keeps the same session
        assertEquals(hosted, presenter.getGameSessionId());

        presenter.openMainMenu();
        presenter.joinGame(" 192.168.1.20 ", 6000);
        assertEquals("192.168.1.20", presenter.getNetworkHostAddress());
        assertEquals(6000, presenter.getNetworkPort());
        assertTrue(presenter.getGameSessionId() != hosted);
        assertTrue(events.size() >= 2, "menu and new game both end the previous session");
        assertEquals(ScreenNames.GAME, navigator.screens.getLast());
    }

    @Test
    void firstGamePlaysTheStoryPrologueOnce() {
        RecordingNavigator navigator = new RecordingNavigator();
        AppPresenter presenter = new AppPresenter(navigator);

        presenter.startLocalGame();
        assertEquals(AppPresenter.PROLOGUE.getLast(), navigator.lastPath, "all four cutscenes play");
        assertEquals(ScreenNames.GAME, navigator.screens.getLast());

        navigator.lastPath = null;
        presenter.openMainMenu();
        presenter.startLocalGame();
        assertEquals(null, navigator.lastPath, "the prologue is not repeated in the same launch");
        assertEquals(ScreenNames.GAME, navigator.screens.getLast());
    }

    @Test
    void singlePlayerRemembersTheChosenSwitchRule() {
        RecordingNavigator navigator = new RecordingNavigator();
        AppPresenter presenter = new AppPresenter(navigator);
        presenter.skipPrologue();

        presenter.startSoloGame("Rift");

        assertEquals(com.paralives.engine.network.NetworkRole.SOLO, presenter.getNetworkRole());
        assertEquals("Rift", presenter.getSwitchStrategyName());
        assertEquals(ScreenNames.GAME, navigator.screens.getLast());
    }

    private static final class RecordingNavigator implements ScreenNavigator {
        private final List<String> screens = new ArrayList<>();
        private String lastAnimation;
        private Path lastPath;
        private String lastPrompt;
        private boolean lastImmediateAdvance;

        @Override
        public void showScreen(String screenName) {
            screens.add(screenName);
        }

        @Override
        public void showAnimation(String animationFileName, Runnable onComplete) {
            lastAnimation = animationFileName;
            if (onComplete != null) {
                onComplete.run();
            }
        }

        @Override
        public void showAnimation(Path videoPath, String promptText,
                                  boolean allowImmediateAdvance, Runnable onComplete) {
            lastPath = videoPath;
            lastPrompt = promptText;
            lastImmediateAdvance = allowImmediateAdvance;
            if (onComplete != null) {
                onComplete.run();
            }
        }
    }
}
