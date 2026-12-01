package com.paralives.app.presenter;

import com.paralives.db.model.Player;
import com.paralives.db.service.AuthService;
import com.paralives.db.service.SessionContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test to verify the authentication flow works correctly.
 * Tests the bug fix where login was accepting ANY credentials.
 */
public class AuthenticationFlowTest {
    
    private AuthService authService;
    private String testEmail;
    
    @BeforeEach
    public void setUp() {
        authService = new AuthService();
        testEmail = "authtest_" + System.currentTimeMillis() + "@test.com";
    }
    
    @AfterEach
    public void tearDown() {
        SessionContext.getInstance().clearSession();
    }
    
    @Test
    public void testLoginWithCorrectCredentials() {
        // Register a new user
        Player registered = authService.register("Test User", testEmail, "password123");
        assertNotNull(registered);
        
        // Login with correct credentials
        Optional<Player> loggedIn = authService.login(testEmail, "password123");
        assertTrue(loggedIn.isPresent(), "Login should succeed with correct credentials");
        assertEquals(testEmail, loggedIn.get().getEmail());
    }
    
    @Test
    public void testLoginWithWrongPassword() {
        // Register a new user
        Player registered = authService.register("Test User", testEmail, "correctpassword");
        assertNotNull(registered);
        
        // Try to login with WRONG password
        Optional<Player> loggedIn = authService.login(testEmail, "wrongpassword");
        assertFalse(loggedIn.isPresent(), "Login should FAIL with wrong password");
    }
    
    @Test
    public void testLoginWithNonExistentEmail() {
        // Try to login with email that doesn't exist
        Optional<Player> loggedIn = authService.login("nonexistent@test.com", "anypassword");
        assertFalse(loggedIn.isPresent(), "Login should FAIL with non-existent email");
    }
    
    @Test
    public void testLoginWithWrongEmailButCorrectPassword() {
        // Register a user
        Player registered = authService.register("Test User", testEmail, "password123");
        assertNotNull(registered);
        
        // Try to login with DIFFERENT email but same password
        Optional<Player> loggedIn = authService.login("different@test.com", "password123");
        assertFalse(loggedIn.isPresent(), "Login should FAIL even if password matches but email is wrong");
    }
    
    @Test
    public void testMultipleUsersWithDifferentCredentials() {
        // Create two users
        String email1 = "user1_" + System.currentTimeMillis() + "@test.com";
        String email2 = "user2_" + System.currentTimeMillis() + "@test.com";
        
        Player user1 = authService.register("User One", email1, "password1");
        Player user2 = authService.register("User Two", email2, "password2");
        
        assertNotNull(user1);
        assertNotNull(user2);
        
        // User1 login with correct credentials
        Optional<Player> login1 = authService.login(email1, "password1");
        assertTrue(login1.isPresent());
        assertEquals(email1, login1.get().getEmail());
        
        // User1 login with User2's password should FAIL
        Optional<Player> crossLogin = authService.login(email1, "password2");
        assertFalse(crossLogin.isPresent(), "User1 should NOT be able to login with User2's password");
        
        // User2 login with correct credentials
        Optional<Player> login2 = authService.login(email2, "password2");
        assertTrue(login2.isPresent());
        assertEquals(email2, login2.get().getEmail());
    }
}
