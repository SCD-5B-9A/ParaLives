package com.paralives.engine.sound;

import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SoundManagerTest {
    private static SoundManager soundManager;

    @BeforeAll
    static void setUp() {
        soundManager = SoundManager.getInstance();
    }

    @Test
    @Order(1)
    void testSingletonInstance() {
        SoundManager instance1 = SoundManager.getInstance();
        SoundManager instance2 = SoundManager.getInstance();
        assertSame(instance1, instance2);
    }

    @Test
    @Order(2)
    void testVolumeControl() {
        soundManager.setVolume(0.7f);
        assertEquals(0.7f, soundManager.getVolume(), 0.01f);

        soundManager.setVolume(1.5f);
        assertEquals(1.0f, soundManager.getVolume(), 0.01f);

        soundManager.setVolume(-0.5f);
        assertEquals(0.0f, soundManager.getVolume(), 0.01f);
    }

    @Test
    @Order(3)
    void testMuteControl() {
        soundManager.setMuted(true);
        assertTrue(soundManager.isMuted());

        soundManager.setMuted(false);
        assertFalse(soundManager.isMuted());
    }

    @Test
    @Order(4)
    void testPlaySFX() {
        assertDoesNotThrow(() -> {
            soundManager.playSFX(SoundPaths.UI_BUTTON_CLICK);
        });
    }

    @Test
    @Order(5)
    void testPlayBGM() {
        assertDoesNotThrow(() -> {
            soundManager.playBGM(SoundPaths.BGM_MENU);
            Thread.sleep(100);
            soundManager.stopBGM();
        });
    }

    @Test
    @Order(6)
    void testPlayMultipleSounds() {
        assertDoesNotThrow(() -> {
            soundManager.playSFX(SoundPaths.UI_BUTTON_CLICK);
            soundManager.playSFX(SoundPaths.UI_SUCCESS);
            soundManager.playSFX(SoundPaths.SFX_DOOR_OPEN);
            soundManager.playSFX(SoundPaths.SFX_FIRE_ATTACK);
        });
    }

    @Test
    @Order(7)
    void testFireAttackSoundResourceExists() {
        assertNotNull(SoundManager.class.getResource(SoundPaths.SFX_FIRE_ATTACK));
    }

    @AfterAll
    static void tearDown() {
        soundManager.dispose();
    }
}
