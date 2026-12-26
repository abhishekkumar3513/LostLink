package com.lostlink.auth;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthThrottleTest {
    @Test
    void limitsPerPeerAndRouteUntilNextWindow() {
        var throttle = new AuthThrottle();
        for (int i = 0; i < 12; i++) assertTrue(throttle.allow("a","/login",1));
        assertFalse(throttle.allow("a","/login",1));
        assertTrue(throttle.allow("b","/login",1));
        assertTrue(throttle.allow("a","/refresh",1));
        assertTrue(throttle.allow("a","/login",2));
    }
}
