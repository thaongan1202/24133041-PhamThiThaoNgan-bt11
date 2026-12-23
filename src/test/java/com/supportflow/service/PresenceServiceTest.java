package com.supportflow.service;

import com.supportflow.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PresenceServiceTest {

    @Test
    void multiTabUserRemainsOnlineUntilAllTabsDisconnect() {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        UserRepository userRepo = mock(UserRepository.class);
        when(userRepo.findByUsername(anyString())).thenReturn(Optional.empty());

        PresenceService service = new PresenceService(template, userRepo);

        service.registerSession("tab-1", "agent1", "AGENT");
        assertTrue(service.isOnline("agent1"));
        assertEquals(1, service.getOnlineAgentCount());

        service.registerSession("tab-2", "agent1", "AGENT");
        assertTrue(service.isOnline("agent1"));
        assertEquals(1, service.getOnlineAgentCount());

        // Closing first tab must NOT mark agent offline
        service.unregisterSession("tab-1");
        assertTrue(service.isOnline("agent1"));
        assertEquals(1, service.getOnlineAgentCount());

        // Closing last tab marks agent offline
        service.unregisterSession("tab-2");
        assertFalse(service.isOnline("agent1"));
        assertEquals(0, service.getOnlineAgentCount());
    }
}
